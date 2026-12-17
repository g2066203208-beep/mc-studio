package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A once-per-player rural opening, using the assigned house, a persistent father, and a real crop. */
@EventBusSubscriber(modid="realwalkers")
public final class FarmOriginTutorial {
    static final String KEY="GodoneFarmLesson", FATHER="GodoneFarmFatherOf";
    static final int HOME=0, ROUTE=1, WORK=2, DONE=3;
    private static final Map<UUID,Long> RETRY=new WeakHashMap<>();
    private static final Map<UUID,Long> PICKED=new WeakHashMap<>();
    private FarmOriginTutorial(){}
    static CompoundTag read(ServerPlayer p){return p.getPersistentData().getCompound("PlayerPersisted").getCompound(KEY);}
    private static void save(ServerPlayer p,CompoundTag n){
        var d=p.getPersistentData();var rows=d.getCompound("PlayerPersisted");rows.put(KEY,n);d.put("PlayerPersisted",rows);
    }
    static void enroll(ServerPlayer p,GodoneOrigin.Choice origin,GodoneOriginSpawn.Arrival home){
        if(origin.kind()!=GodoneOrigin.Kind.EXISTING||!home.house()||
            !(origin.background()==GodoneOrigin.Background.FARM||
              origin.background()==GodoneOrigin.Background.DEFAULT&&"villager".equals(origin.god())))return;
        if(read(p).contains("Stage"))return;
        var n=new CompoundTag();n.putInt("Stage",HOME);n.putLong("Bed",home.bed().asLong());
        n.putLong("Home",home.spawn().asLong());n.putString("Town",home.town());save(p,n);
    }
    public static boolean guides(Walker w){return w.getPersistentData().hasUUID(FATHER);}
    private static void say(ServerPlayer p,String line){OriginSpeech.show(p,actor(p.serverLevel(),read(p)),line,"",1,null);}
    private static void invite(ServerPlayer p,Walker w){
        if(!OriginSpeech.pending(p,w))OriginSpeech.show(p,w,"起床啦，田里有熟麦子。穿好鞋，咱们一起下地。","下地干活",1,v->accept(v,w));
    }
    private static Walker actor(ServerLevel l,CompoundTag n){
        return n.hasUUID("Father")&&l.getEntity(n.getUUID("Father")) instanceof Walker w&&w.isAlive()?w:null;
    }
    private static BlockPos stand(ServerLevel l,BlockPos base,int radius,Vec3 away){
        for(int r=0;r<=radius;r++)for(int dy:new int[]{0,1,-1})for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            var at=base.offset(x,dy,z);if(Vec3.atBottomCenterOf(at).distanceToSqr(away)<.8)continue;
            if(GodoneOriginSpawn.safe(l,at))return at.immutable();
        }return null;
    }
    private static Walker father(ServerPlayer p,ServerLevel l,CompoundTag n){
        var bed=BlockPos.of(n.getLong("Bed"));var home=BlockPos.of(n.getLong("Home"));
        if(!bed.closerToCenterThan(p.position(),7)||!l.getBlockState(bed).getOptionalValue(BedBlock.PART).filter(q->q==BedPart.HEAD).isPresent())return null;
        var near=stand(l,home,2,p.position());if(near==null||!GodoneOriginSpawn.underRoof(l,near))return null;
        var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("realwalkers","walker"));
        if(!(type.create(l) instanceof Walker w))return null;
        w.moveTo(near.getX()+.5,near.getY(),near.getZ()+.5,0,0);w.setCustomName(Component.literal("老爸 · 农夫"));
        w.setPersistenceRequired();w.assignSocial(n.getString("Town"),"farmer");w.ensureCatalogSkin();
        w.getPersistentData().putUUID(FATHER,p.getUUID());w.setCustomNameVisible(false);
        if(!l.addFreshEntity(w))return null;
        n.putUUID("Father",w.getUUID());
        // Start from the actual bed once. Vanilla keeps its own sleep restrictions and wake behavior.
        if(!n.getBoolean("Greeted")){
            n.putBoolean("Greeted",true);
            if(l.isNight()&&!p.isSleeping()&&bed.closerToCenterThan(p.position(),3))p.startSleepInBed(bed);
            w.getLookControl().setLookAt(p,45,30);w.swing(InteractionHand.MAIN_HAND,true);
            if(!p.isSleeping())invite(p,w);
        }
        save(p,n);return w;
    }
    record Field(BlockPos crop,BlockPos stand){}
    private static Field field(ServerLevel l,Walker w,String town){
        var base=w.blockPosition();var map=dev.realwalkers.SettlementMap.get(l);var nav=w.getNavigation();
        var found=new ArrayList<BlockPos>();var q=new BlockPos.MutableBlockPos();
        for(int dz=-32;dz<=32;dz++)for(int dx=-32;dx<=32;dx++){
            if(dx*dx+dz*dz>32*32)continue;int x=base.getX()+dx,z=base.getZ()+dz;
            q.set(x,base.getY(),z);if(!GodoneOriginSpawn.loaded(l,q))continue;
            for(int y=base.getY()-4;y<=base.getY()+6;y++){
                q.set(x,y,z);var state=l.getBlockState(q);
                if(state.getBlock() instanceof CropBlock crop&&crop.isMaxAge(state)&&
                   map.settlementAt(new net.minecraft.world.level.ChunkPos(q)).filter(town::equals).isPresent()){found.add(q.immutable());break;}
            }
        }
        found.sort(Comparator.comparingDouble(p->p.distSqr(base)));
        for(var crop:found.stream().limit(28).toList()){
            var edge=stand(l,crop,2,Vec3.atBottomCenterOf(crop));
            if(edge!=null){var path=nav.createPath(edge,0);if(path!=null&&path.canReach())return new Field(crop,edge);}
        }
        return null;
    }
    private static Field familyPlot(ServerLevel l,Walker w,String town){
        var map=SettlementMap.get(l);var base=w.blockPosition();
        for(int r=5;r<=19;r+=2)for(int dx=-r;dx<=r;dx+=2)for(int dz=-r;dz<=r;dz+=2){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            if(!GodoneOriginSpawn.loaded(l,base.offset(dx,0,dz)))continue;
            var center=l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,base.offset(dx,0,dz));
            if(Math.abs(center.getY()-base.getY())>4||!l.canSeeSky(center))continue;
            var walk=stand(l,center.north(3),1,Vec3.atBottomCenterOf(center));
            if(walk==null)continue;
            boolean clean=true;
            for(int x=-1;x<=1&&clean;x++)for(int z=-1;z<=1;z++){
                var a=center.offset(x,0,z);if(!GodoneOriginSpawn.loaded(l,a)){clean=false;break;}
                var ground=l.getBlockState(a.below());
                if(!l.isEmptyBlock(a)||!l.isEmptyBlock(a.above())||!l.canSeeSky(a)||
                    !(ground.is(Blocks.GRASS_BLOCK)||ground.is(Blocks.DIRT))||
                    !map.settlementAt(new net.minecraft.world.level.ChunkPos(a)).filter(town::equals).isPresent()){clean=false;break;}
            }
            if(!clean)continue;
            var path=w.getNavigation().createPath(walk,0);if(path==null||!path.canReach())continue;
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                var a=center.offset(x,0,z);
                if(x==0&&z==0){l.setBlockAndUpdate(a.below(),Blocks.WATER.defaultBlockState());continue;}
                l.setBlockAndUpdate(a.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
                var crop=(CropBlock)Blocks.WHEAT;
                l.setBlockAndUpdate(a,crop.getStateForAge(x==0&&z==-1?crop.getMaxAge():0));
            }
            return new Field(center.north(),walk);
        }return null;
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post e){
        var server=e.getServer();if(server.getTickCount()%10!=0)return;
        for(var p:server.overworld().players()){
            var n=read(p);if(!n.contains("Stage")||n.getInt("Stage")>=DONE||!p.isAlive()||p.isSpectator())continue;
            var l=p.serverLevel();var w=actor(l,n);if(w==null){if(!n.hasUUID("Father"))father(p,l,n);continue;}
            if(n.getInt("Stage")==HOME&&!p.isSleeping()&&p.closerThan(w,9)&&l.getGameTime()>=RETRY.getOrDefault(p.getUUID(),0L))invite(p,w);
            if(n.getInt("Stage")==WORK&&PICKED.remove(p.getUUID(),n.getLong("Crop"))){
                var at=BlockPos.of(n.getLong("Crop"));
                if(l.getBlockState(at).isAir()){
                    n.putInt("Stage",DONE);save(p,n);say(p,"干得好。麦子你先收着，地里的活儿就这么开始。");
                    w.getNavigation().stop();w.getPersistentData().remove(FATHER);
                }
                continue;
            }
            if(n.getInt("Stage")!=ROUTE)continue;
            var edge=BlockPos.of(n.getLong("FieldStand"));
            if(w.position().distanceToSqr(p.position())>49){w.getNavigation().stop();continue;}
            if(edge.closerToCenterThan(w.position(),1.4)&&edge.closerToCenterThan(p.position(),4.5)){
                w.getNavigation().stop();n.putInt("Stage",WORK);save(p,n);
                w.getLookControl().setLookAt(Vec3.atCenterOf(BlockPos.of(n.getLong("Crop"))));w.swing(InteractionHand.MAIN_HAND,true);
                say(p,"就是面前这株熟麦子。把它收了，我们今天就算开了个好头。");continue;
            }
            if(w.getNavigation().isDone()){
                var nav=w.getNavigation();if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
                nav.moveTo(edge.getX()+.5,edge.getY(),edge.getZ()+.5,.75);
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) static void talk(PlayerInteractEvent.EntityInteract e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!(e.getTarget() instanceof Walker w)
            ||!guides(w)||!w.getPersistentData().getUUID(FATHER).equals(p.getUUID())||p.isSleeping()||!p.closerThan(w,4)||!p.hasLineOfSight(w))return;
        var n=read(p);if(!n.hasUUID("Father")||!n.getUUID("Father").equals(w.getUUID())||n.getInt("Stage")>=DONE)return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(n.getInt("Stage")==WORK){say(p,"收一株熟麦子就行，别踩田垄。");return;}
        if(n.getInt("Stage")==ROUTE){say(p,"我在前头，跟上就行。");return;}
        invite(p,w);
    }
    private static void accept(ServerPlayer p,Walker w){
        var n=read(p);if(p.isSleeping()||!p.closerThan(w,4)||!p.hasLineOfSight(w)||!n.hasUUID("Father")||
            !n.getUUID("Father").equals(w.getUUID())||n.getInt("Stage")!=HOME)return;
        var l=p.serverLevel();long now=l.getGameTime();if(now<RETRY.getOrDefault(p.getUUID(),0L))return;RETRY.put(p.getUUID(),now+100);
        if(w.getNavigation() instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
        var field=field(l,w,n.getString("Town"));
        if(field==null)field=familyPlot(l,w,n.getString("Town"));
        if(field==null){say(p,"这会儿还没找到一块能走过去的熟田。等田熟了，或路通了，再来叫我。");return;}
        n.putLong("Crop",field.crop().asLong());n.putLong("FieldStand",field.stand().asLong());
        n.putInt("Stage",ROUTE);save(p,n);say(p,"来，沿着田埂走。");
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) static void harvest(BlockEvent.BreakEvent e){
        if(!(e.getPlayer() instanceof ServerPlayer p)||p.isCreative()||p.isSpectator())return;
        var n=read(p);if(n.getInt("Stage")!=WORK||e.getPos().asLong()!=n.getLong("Crop")||
           !(e.getState().getBlock() instanceof CropBlock crop)||!crop.isMaxAge(e.getState()))return;
        // Confirm the real world changed on the following server tick.
        PICKED.put(p.getUUID(),e.getPos().asLong());
    }
}
