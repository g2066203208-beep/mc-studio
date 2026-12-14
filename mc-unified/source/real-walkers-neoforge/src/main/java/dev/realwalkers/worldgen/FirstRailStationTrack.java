package dev.realwalkers.worldgen;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native Create double-track starter, enabled only for deliberate construction in the surveyed original save. */
@EventBusSubscriber(modid = "realwalkers")
public final class FirstRailStationTrack {
    private static final boolean ENABLED = Boolean.getBoolean("godone.buildQichengRailStarter");
    private static final int X0=-4224, X1=-4193, Y=99, A=12413, B=12419;
    private static ServerPlayer camera;
    private static Vec3 origin;
    private static float yaw, pitch;
    private static GameType mode;
    private static int stageTick;
    private static volatile int phase;
    private static final List<BlockPos> placed = new ArrayList<>();

    private FirstRailStationTrack() {}

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        if(!ENABLED || phase==3 || server.getTickCount()<140 || server.getPlayerCount()!=1) return;
        var level=server.overworld();
        if(level.getSeed()!=162601 || !"Qicheng".equals(server.getWorldData().getLevelName())) return;
        int t=server.getTickCount();
        try {
            if(phase==0) {
                var p=server.getPlayerList().getPlayers().getFirst();
                if(p.serverLevel()!=level || !p.isAlive() || p.isPassenger()) return;
                camera=p; origin=p.position(); yaw=p.getYRot(); pitch=p.getXRot();
                mode=p.gameMode.getGameModeForPlayer();
                p.setGameMode(GameType.SPECTATOR);
                p.connection.teleport(-4208,106,12408,0,24);
                stageTick=t; phase=1; return;
            }
            if(t-stageTick<30) return;
            var raw=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:track"));
            if(!(raw instanceof TrackBlock track)) throw new IllegalStateException("Create track not present");
            var desired=track.defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.XO);
            if(phase==1) {
                if(!level.hasChunkAt(new BlockPos(X0,Y,A)) || !level.hasChunkAt(new BlockPos(X1,Y,B))) {
                    if(t-stageTick>240) throw new IllegalStateException("Surveyed chunks are not available");
                    return;
                }
                var box=new AABB(X0,Y,A-2,X1+1,Y+6,B+3);
                if(!level.getEntities(camera,box,e->e.isAlive()).isEmpty()) {
                    if(t-stageTick>240) throw new IllegalStateException("Track envelope occupied");
                    return;
                }
                int existing=0;
                for(int x=X0;x<=X1;x++) for(int z=A-2;z<=B+2;z++) for(int y=Y;y<Y+6;y++){
                    var pos=new BlockPos(x,y,z);
                    var old=level.getBlockState(pos);
                    boolean rail=y==Y && (z==A || z==B);
                    if(rail && old.equals(desired)) { existing++; continue; }
                    if(!old.isAir()) throw new IllegalStateException("Unexpected obstruction "+pos);
                }
                if(existing!=0 && existing!=64) throw new IllegalStateException("Partial existing work, no changes");
                for(int x=X0;x<=X1;x++) for(int z:new int[]{A,B}) {
                    var pos=new BlockPos(x,Y,z);
                    if(!level.getBlockState(pos.below()).is(Blocks.POLISHED_TUFF))
                        throw new IllegalStateException("Support changed "+pos.below());
                }
                if(existing==0)for(int x=X0;x<=X1;x++) for(int z:new int[]{A,B}) {
                    var pos=new BlockPos(x,Y,z);
                    if(!level.setBlock(pos,desired,Block.UPDATE_ALL))
                        throw new IllegalStateException("Native placement rejected "+pos);
                    placed.add(pos);
                }
                stageTick=t; phase=2; return;
            }
            for(int x=X0;x<=X1;x++)for(int z:new int[]{A,B})
                if(!level.getBlockState(new BlockPos(x,Y,z)).equals(desired))
                    throw new IllegalStateException("Rail no longer matches at "+x+"/"+z);
            TrackGraph left=line(A), right=line(B);
            if(left==null || right==null || left==right) throw new IllegalStateException("Distinct native graph edges not found");
            restore();
            server.saveEverything(true,true,true);
            phase=3;
            LogUtils.getLogger().info("GODONE_RAIL_STARTER PASS blocks=64 tracks=2 length=32 y=99 nativeGraphs=2");
        } catch (RuntimeException failure) {
            for(var pos:placed) level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            restore(); phase=3;
            LogUtils.getLogger().error("GODONE_RAIL_STARTER FAILED; rolled back this run only",failure);
        }
    }

    private static TrackGraph line(int z) {
        for(var g:Create.RAILWAYS.trackNetworks.values()) {
            for(var p:g.getNodes()) {
                var a=p.getLocation();
                if(Math.abs(a.x-X0)>.05 || Math.abs(a.z-(z+.5))>.05 || Math.abs(a.y-Y)>.5) continue;
                var todo=new ArrayDeque<com.simibubi.create.content.trains.graph.TrackNode>();
                var visited=new HashSet<com.simibubi.create.content.trains.graph.TrackNode>();
                todo.add(g.locateNode(p));
                while(!todo.isEmpty()) {
                    var node=todo.removeFirst();
                    if(!visited.add(node))continue;
                    var here=node.getLocation().getLocation();
                    if(Math.abs(here.x-(X1+1))<.05)return g;
                    for(var e:g.getConnectionsFrom(node).entrySet()) {
                        var next=e.getKey().getLocation().getLocation();
                        if(!e.getValue().isTurn() && next.x>here.x && next.x<=X1+1+.05 &&
                           Math.abs(next.z-a.z)<.05 && Math.abs(next.y-a.y)<.05 &&
                           Math.abs(e.getValue().getLength()-(next.x-here.x))<.05)
                            todo.add(e.getKey());
                    }
                }
            }
        }
        return null;
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        if(!ENABLED || phase==3)return;
        for(var pos:placed) event.getServer().overworld().setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        restore(); phase=3;
    }

    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
    public static final class Client {
        private static int ticks;
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            if(ENABLED && phase==3 && ++ticks==30) Minecraft.getInstance().stop();
        }
    }

    private static void restore() {
        if(camera!=null && origin!=null) {
            camera.connection.teleport(origin.x,origin.y,origin.z,yaw,pitch);
            camera.setGameMode(mode);
            camera=null;
        }
    }
}
