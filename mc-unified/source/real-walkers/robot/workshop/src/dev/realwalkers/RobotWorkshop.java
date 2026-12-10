package dev.realwalkers;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Actual isolated construction spaces; no block copying, movement or permanent chunk tickets. */
@EventBusSubscriber(modid="realwalkers")
public final class RobotWorkshop {
    static final ResourceKey<Level> LEVEL=ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath("realwalkers","robot_workshop"));
    private static final int STRIDE=512,COLUMNS=128,FLOOR=80,HALF=12,MAX_HEIGHT=28;
    private static final String BACK="realwalkers_robot_workshop_return";
    private RobotWorkshop(){}
    record Plot(int id){
        int x(){return STRIDE*(id%COLUMNS);}
        int z(){return STRIDE*(id/COLUMNS);}
        BlockPos center(){return new BlockPos(x(),FLOOR,z());}
        BlockPos entry(){return center().offset(0,1,-9);}
        boolean room(BlockPos pos){return Math.abs(pos.getX()-x())<=HALF && Math.abs(pos.getZ()-z())<=HALF
            && pos.getY()>=FLOOR && pos.getY()<=FLOOR+MAX_HEIGHT;}
        boolean build(BlockPos pos){
            return room(pos) && pos.getY()>FLOOR
                && !(Math.abs(pos.getX()-entry().getX())<=1 && Math.abs(pos.getZ()-entry().getZ())<=1);
        }
    }
    static final class Plots extends SavedData {
        static final SavedData.Factory<Plots> FACTORY=new SavedData.Factory<>(Plots::new,Plots::load);
        final Map<UUID,Integer> ids=new HashMap<>();
        int next;
        Plot find(UUID who){Integer id=ids.get(who);return id==null?null:new Plot(id);}
        Plot allocate(UUID who){
            Plot existing=find(who);
            if(existing!=null)return existing;
            if(next>=COLUMNS*128)throw new IllegalStateException("Robot workshop plot limit reached");
            int id=next++;
            ids.put(who,id);setDirty();return new Plot(id);
        }
        private static Plots load(CompoundTag root,HolderLookup.Provider lookup){
            Plots a=new Plots();a.next=root.getInt("next");
            var entries=root.getCompound("rooms");
            for(String key:entries.getAllKeys()){
                try{int id=entries.getInt(key);if(id>=0&&id<COLUMNS*128){a.ids.put(UUID.fromString(key),id);a.next=Math.max(a.next,id+1);}}
                catch(IllegalArgumentException ignored){}
            }
            return a;
        }
        @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider lookup){
            CompoundTag entries=new CompoundTag();
            for(var pair:ids.entrySet())entries.putInt(pair.getKey().toString(),pair.getValue());
            root.put("rooms",entries);root.putInt("next",next);return root;
        }
    }
    private static Plots plots(ServerLevel level){
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Plots.FACTORY,"realwalkers_robot_workshop");
    }
    private static boolean permitted(ServerPlayer p,BlockPos at){
        Plot plot=plots(p.serverLevel()).find(p.getUUID());return plot!=null&&plot.build(at);
    }
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("robotworkshop")
            .then(Commands.literal("enter").executes(c->enter(c.getSource().getPlayerOrException())))
            .then(Commands.literal("leave").executes(c->leave(c.getSource().getPlayerOrException()))));
    }
    private static int enter(ServerPlayer p){
        var target=p.server.getLevel(LEVEL);
        if(target==null){p.sendSystemMessage(Component.literal("机器人装配维度未加载。"));return 0;}
        Plots rooms=plots(p.serverLevel());
        Plot plot=rooms.allocate(p.getUUID());
        try{prepare(target,plot);}catch(IllegalStateException ex){p.sendSystemMessage(Component.literal(ex.getMessage()));return 0;}
        if(!p.level().dimension().equals(LEVEL)){
            CompoundTag ret=new CompoundTag();
            ret.putString("dim",p.level().dimension().location().toString());
            ret.putDouble("x",p.getX());ret.putDouble("y",p.getY());ret.putDouble("z",p.getZ());
            ret.putFloat("yaw",p.getYRot());ret.putFloat("pitch",p.getXRot());
            p.getPersistentData().put(BACK,ret);
        }
        var pos=plot.entry();
        boolean ok=p.teleportTo(target,pos.getX()+.5,pos.getY(),pos.getZ()+.5,Set.of(),0,0);
        if(ok)p.sendSystemMessage(Component.literal("你的专属机器人装配工坊 #"+plot.id()+"。可放真实方块。/robotworkshop leave 返回。"));
        return ok?1:0;
    }
    private static int leave(ServerPlayer p){
        if(!p.level().dimension().equals(LEVEL))return 0;
        CompoundTag ret=p.getPersistentData().getCompound(BACK);
        ResourceLocation dim=ResourceLocation.tryParse(ret.getString("dim"));
        var destination=dim==null?null:p.server.getLevel(ResourceKey.create(Registries.DIMENSION,dim));
        boolean ok;
        if(destination==null||destination.dimension().equals(LEVEL)){
            var world=p.server.overworld();var spawn=world.getSharedSpawnPos();
            ok=p.teleportTo(world,spawn.getX()+.5,spawn.getY(),spawn.getZ()+.5,Set.of(),0,0);
        }else ok=p.teleportTo(destination,ret.getDouble("x"),ret.getDouble("y"),ret.getDouble("z"),Set.of(),ret.getFloat("yaw"),ret.getFloat("pitch"));
        if(ok){p.getPersistentData().remove(BACK);p.sendSystemMessage(Component.literal("已返回原世界。"));}
        return ok?1:0;
    }
    private static void prepare(ServerLevel level,Plot p){
        if(!level.getBlockState(p.center()).isAir())return;
        for(int x=-HALF;x<=HALF;x++)for(int z=-HALF;z<=HALF;z++){
            var here=p.center().offset(x,0,z);
            if(!level.getBlockState(here).isAir())throw new IllegalStateException("工坊位置已有方块，未覆盖。");
        }
        for(int x=-HALF;x<=HALF;x++)for(int z=-HALF;z<=HALF;z++){
            var here=p.center().offset(x,0,z);
            boolean rim=Math.abs(x)==HALF||Math.abs(z)==HALF;
            Block material=rim?Blocks.DEEPSLATE_TILES:x%4==0||z%4==0?Blocks.SMOOTH_STONE:Blocks.POLISHED_ANDESITE;
            if(x==0&&z==0)material=Blocks.SEA_LANTERN;
            level.setBlock(here,material.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
    }
    @SubscribeEvent public static void onClone(PlayerEvent.Clone e){
        if(e.getOriginal().getPersistentData().contains(BACK))
            e.getEntity().getPersistentData().put(BACK,e.getOriginal().getPersistentData().getCompound(BACK).copy());
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p)||!p.level().dimension().equals(LEVEL)||p.tickCount%10!=0)return;
        Plot plot=plots(p.serverLevel()).find(p.getUUID());
        if(plot==null){leave(p);return;}
        var at=p.blockPosition();
        if(Math.abs(at.getX()-plot.x())>HALF+3||Math.abs(at.getZ()-plot.z())>HALF+3||at.getY()<FLOOR-4||at.getY()>FLOOR+MAX_HEIGHT+3){
            var home=plot.entry();p.teleportTo(home.getX()+.5,home.getY(),home.getZ()+.5);p.resetFallDistance();
        }
    }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e){
        if(e.getPlayer() instanceof ServerPlayer p && p.level().dimension().equals(LEVEL) && !permitted(p,e.getPos()))e.setCanceled(true);
    }
    @SubscribeEvent public static void placeBlock(BlockEvent.EntityPlaceEvent e){
        if(e.getEntity() instanceof ServerPlayer p && p.level().dimension().equals(LEVEL) && !permitted(p,e.getPos()))e.setCanceled(true);
    }
    @SubscribeEvent public static void use(PlayerInteractEvent.RightClickBlock e){
        if(e.getEntity() instanceof ServerPlayer p && p.level().dimension().equals(LEVEL)){
            Plot plot=plots(p.serverLevel()).find(p.getUUID());
            if(plot==null||!plot.room(e.getPos()))e.setCanceled(true);
        }
    }
    public static void main(String[] args){
        Plot first=new Plot(0),next=new Plot(1),newRow=new Plot(COLUMNS);
        if(first.x()==next.x()||newRow.z()==first.z()||first.room(next.center())
                ||first.build(first.entry())||first.build(first.center())||!first.build(first.center().above())
                ||first.room(first.center().offset(HALF+1,1,0)))throw new AssertionError();
        System.out.println("ROBOT_WORKSHOP_OK independent plots, creation floor and entry protection");
    }
}
