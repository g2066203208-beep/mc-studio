package dev.realwalkers.inkpaper;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

/** World-space display entities, managed only by the integrated server. */
@EventBusSubscriber(modid="realwalkers")
public final class PaperScene {
    private static final HashMap<UUID,ArrayList<Entity>> BOARDS=new HashMap<>();
    private static final HashMap<UUID,ArrayDeque<AirDot>> AIR=new HashMap<>();
    private static final int MAX_AIR=128;
    private record AirDot(Entity entity,PaperDomainLayout.Dot ink){}
    private record Domain(int until,ArrayList<Entity> markers){}
    private static final HashMap<UUID,Domain> DOMAINS=new HashMap<>();
    private static final Block[] PIGMENT={Blocks.YELLOW_CONCRETE,Blocks.ORANGE_CONCRETE,Blocks.RED_CONCRETE,
        Blocks.PINK_CONCRETE,Blocks.BLUE_CONCRETE,Blocks.CYAN_CONCRETE};

    static void unfold(ServerPlayer p,Vec3 center,Vec3 right,Vec3 normal){
        fold(p.getUUID());
        if(!valid(p,center))return;
        double theta=Math.atan2(-right.z,right.x);
        var q=(float)Math.sin(theta*.5);var w=(float)Math.cos(theta*.5);
        var parts=new ArrayList<Entity>(4);
        panel(p,parts,center,right,normal,-.80,-.496,-.074,1.60,.992,.070,Blocks.STRIPPED_DARK_OAK_WOOD,q,w);
        panel(p,parts,center,right,normal,-.76,-.456,-.010,1.52,.912,.014,Blocks.SMOOTH_SANDSTONE,q,w);
        panel(p,parts,center,right,normal,-.12,.443,.012,.24,.047,.026,Blocks.OXIDIZED_COPPER,q,w);
        panel(p,parts,center,right,normal,-.59,-.509,.008,1.18,.039,.060,Blocks.STRIPPED_SPRUCE_WOOD,q,w);
        if(parts.size()==4){
            BOARDS.put(p.getUUID(),parts);
            org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER WORLD_CANVAS serverEntities={} center={} facing={}",parts.size(),center,normal);
        } else parts.forEach(Entity::discard);
    }
    private static boolean valid(ServerPlayer p,Vec3 point){
        return Double.isFinite(point.x)&&Double.isFinite(point.y)&&Double.isFinite(point.z)
            &&point.distanceToSqr(p.getEyePosition())<16
            &&p.serverLevel().hasChunkAt(BlockPos.containing(point));
    }
    private static void panel(ServerPlayer p,ArrayList<Entity> out,Vec3 center,Vec3 right,Vec3 normal,
                              double u,double v,double depth,double x,double y,double z,Block kind,float q,float w){
        var position=center.add(right.scale(u)).add(0,v,0).add(normal.scale(depth));
        var entity=make(p.serverLevel(),position,kind,x,y,z,q,w,"ink_world_canvas");
        if(entity!=null)out.add(entity);
    }
    static void dot(ServerPlayer p,Vec3 position,int swatch){
        if(swatch<0||swatch>=PIGMENT.length||!valid(p,position))return;
        var at=BlockPos.containing(position);
        if(!p.serverLevel().getBlockState(at).getCollisionShape(p.serverLevel(),at).isEmpty())return;
        var points=AIR.computeIfAbsent(p.getUUID(),k->new ArrayDeque<>());
        var entity=make(p.serverLevel(),position.add(-.03125,-.03125,-.03125),PIGMENT[swatch],.0625,.0625,.0625,0,1,"ink_air_dot");
        if(entity==null)return;
        if(points.isEmpty())org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER AIR_DOT entity={} position={} swatch={}",entity.getId(),position,swatch);
        points.addLast(new AirDot(entity,new PaperDomainLayout.Dot(position,swatch)));
        while(points.size()>MAX_AIR)points.removeFirst().entity.discard();
    }
    static void fold(UUID owner){
        var previous=BOARDS.remove(owner);
        if(previous!=null){previous.forEach(Entity::discard);org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER WORLD_CANVAS_REMOVED serverEntities={}",previous.size());}
    }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e){clear(e);}
    @SubscribeEvent public static void change(PlayerEvent.PlayerChangedDimensionEvent e){clear(e);}
    private static void clear(PlayerEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        fold(p.getUUID());
        var previous=AIR.remove(p.getUUID());
        if(previous!=null)previous.forEach(stroke->stroke.entity.discard());
        retract(p.getUUID());
    }
    static void openDomain(ServerPlayer p){
        var strokes=AIR.get(p.getUUID());
        if(strokes==null||strokes.isEmpty())return;
        retract(p.getUUID());
        var f=p.getLookAngle();var axis=new Vec3(f.x,0,f.z).normalize();
        var center=p.position().add(axis.scale(5)).add(0,3,0);
        var dots=PaperDomainLayout.at(strokes.stream().map(AirDot::ink).toList(),center);
        var stage=new ArrayList<Entity>();
        for(var k:dots){
            var pos=k.center();var b=BlockPos.containing(pos);
            if(!p.serverLevel().hasChunkAt(b)||!p.serverLevel().getBlockState(b).getCollisionShape(p.serverLevel(),b).isEmpty()){
                stage.forEach(Entity::discard);return;
            }
            var obj=make(p.serverLevel(),pos.add(-.15,-.15,-.15),PIGMENT[k.swatch()],.30,.30,.30,0,1,"ink_domain_dot");
            if(obj==null){stage.forEach(Entity::discard);return;}stage.add(obj);
        }
        if(!stage.isEmpty()){
            DOMAINS.put(p.getUUID(),new Domain(p.getServer().getTickCount()+PaperDomainLayout.DURATION,stage));
            org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER DOMAIN_PROJECTION entityCount={} mutatesBlocks=false",stage.size());
        }
    }
    private static void retract(UUID owner){
        var domain=DOMAINS.remove(owner);
        if(domain!=null)domain.markers.forEach(Entity::discard);
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        var i=DOMAINS.values().iterator();int now=e.getServer().getTickCount();
        while(i.hasNext()){var d=i.next();if(now>=d.until){d.markers.forEach(Entity::discard);i.remove();}}
    }
    private static Display.BlockDisplay make(ServerLevel level,Vec3 position,Block kind,double x,double y,double z,float q,float w,String tag){
        var entity=new Display.BlockDisplay(EntityType.BLOCK_DISPLAY,level);
        var data=new CompoundTag(); var state=new CompoundTag();
        state.putString("Name",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(kind).toString());
        data.put("block_state",state);
        var t=new CompoundTag();t.put("translation",values(0,0,0));t.put("left_rotation",values(0,q,0,w));
        t.put("right_rotation",values(0,0,0,1));t.put("scale",values((float)x,(float)y,(float)z));data.put("transformation",t);
        data.putFloat("width",3);data.putFloat("height",3);data.putFloat("view_range",.75f);
        entity.load(data);entity.setPos(position);entity.addTag(tag);
        return level.addFreshEntity(entity)?entity:null;
    }
    private static ListTag values(float... numbers){
        var row=new ListTag();for(var n:numbers)row.add(FloatTag.valueOf(n));return row;
    }
    private PaperScene(){}
}
