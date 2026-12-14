package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original Qicheng only, deliberately armed. Shapes and seals the below-valley great hall. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfWallSpiralBuild {
    private static final boolean ON=Boolean.getBoolean("godone.dwarfWallSpiralBuild");
    private static final Path ARM=Path.of(".dwarf-wall-spiral"), DIR=Path.of("evidence/dwarf-wall-spiral-655");
    private static final int X=-8608,Y=227,Z=8864,FLOOR=195,RX=84,RY=46,RZ=116;
    private static final TicketType<ChunkPos> LOAD=TicketType.create("godone_dwarf_hall",Comparator.comparingLong(ChunkPos::toLong),1000);
    private static final List<ChunkPos> chunks=new ArrayList<>();
    private static final BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
    private static ChunkPos ticket;
    private static CompletableFuture<ChunkResult<ChunkAccess>> loading;
    private static int index,cursor,pass,started,closedAt;
    private static final boolean RESUME=true;
    private static java.util.Map<ChunkPos, List<java.util.Map.Entry<BlockPos,net.minecraft.world.level.block.state.BlockState>>> plan;
    private static int minimumTerrain=Integer.MAX_VALUE, minimumCover=Integer.MAX_VALUE;
    private static boolean placing;
    private static final Path RESUME_FILE=DIR.resolve("resume.tsv");
    private static final Path FILM=Path.of(System.getProperty("godone.dwarfFilm","evidence/dwarf-wall-spiral-655"));
    private static long lastEdit;
    private static volatile boolean closeClient;
    private static int filmPhase;
    private static MobEffectInstance oldNight;
    private static long excavated,sealed,water,inspected,violations;
    private static boolean done, initialized;
    private static ServerPlayer cam;
    private static Vec3 home; private static GameType mode; private static float yaw,pitch;

    private DwarfWallSpiralBuild() {}
    private static double shape(int x,int y,int z) {
        double d=(x-X)/(double)RX, e=(y-Y)/(double)RY, f=(z-Z)/(double)RZ;
        // Long vaulted roof with subtle ribs and natural longitudinal modulation, not a rectangular box.
        return d*d+e*e+f*f+(.028*Math.cos((z-Z)*.142)+.014*Math.sin((x-X)*.21))*(d*d+f*f);
    }
    private static boolean interior(int x,int y,int z){
        return y>=FLOOR&&y<=Y+RY&&shape(x,y,z)<=1;
    }
    private static boolean shell(int x,int y,int z){
        return y>=FLOOR-2&&y<=Y+RY+3&&shape(x,y,z)<=1.10&&!interior(x,y,z);
    }
    @SubscribeEvent public static void step(ServerTickEvent.Post event) {
        if(!ON || done || !Files.isRegularFile(ARM))return;
        var s=event.getServer();var w=s.overworld();int t=s.getTickCount();
        if(s.isDedicatedServer() || s.getPlayerCount()!=1 || t<105 ||
            !"Qicheng".equals(s.getWorldData().getLevelName()) || w.getSeed()!=162601L || w.getHeight()<1000)return;
        try {
            if(!initialized){
                Files.createDirectories(DIR);
                cam=s.getPlayerList().getPlayers().getFirst();
                if(cam.serverLevel()!=w||!cam.isAlive()||cam.isPassenger())return;
                home=cam.position();yaw=cam.getYRot();pitch=cam.getXRot();mode=cam.gameMode.getGameModeForPlayer();
                plan=DwarfWallSpiralPlan.build().entrySet().stream().collect(java.util.stream.Collectors.groupingBy(e->new ChunkPos(e.getKey())));
                chunks.addAll(plan.keySet());
                Files.createDirectories(FILM);
                s.getPlayerList().setViewDistance(6);
                s.getPlayerList().setSimulationDistance(4);
                chunks.sort(Comparator.comparingLong(c->(long)(c.getMiddleBlockX()-X)*(c.getMiddleBlockX()-X)
                            +(long)(c.getMiddleBlockZ()-Z)*(c.getMiddleBlockZ()-Z)));
                cam.setGameMode(GameType.SPECTATOR);
                cam.connection.teleport(X+.5,Y+2,Z+.5,0,0);
                started=t;initialized=true;
                LogUtils.getLogger().info("DWARF_SPIRAL ARMED chunks={} bounds x={} y={} z={} floor={}",
                    chunks.size(), X,Y,Z,FLOOR);
            }
            var src=w.getChunkSource();
            if(index>=chunks.size()&&!placing){
                Files.writeString(DIR.resolve("preflight.txt"),"min_surface="+minimumTerrain+" min_terrain_cover="+minimumCover+" chunks="+chunks.size()+"\n");
                LogUtils.getLogger().info("DWARF_SPIRAL PREFLIGHT surface={} cover={} chunks={}",minimumTerrain,minimumCover,chunks.size());
                placing=true; index=0;
            }
            if(index>=chunks.size()){
                if(!RESUME){done=true;restore();return;}
                if(filmPhase==0){
                    // Flush the edited overworld from the construction location; do not
                    // start a cold teleport right before the save.
                    src.save(true);
                    Files.writeString(DIR.resolve("result.txt"),"finished=true resumed="+chunks.size()+" removed="+excavated+
                        " seals="+sealed+" drained="+water+" inspected="+inspected+" violations="+violations+"\n");
                    LogUtils.getLogger().info("DWARF_SPIRAL CHECKPOINT resumed={} removed={} violations={}",chunks.size(),excavated,violations);
                    oldNight=cam.getEffect(MobEffects.NIGHT_VISION);
                    if(oldNight!=null)oldNight=new MobEffectInstance(oldNight);
                    cam.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,800,0,false,false,false));
                    cam.connection.teleport(X+23,231,Z-57,64,-7);
                    closedAt=t;filmPhase=1;return;
                }
                if(filmPhase==1 && t-closedAt>=220){
                    Files.writeString(FILM.resolve("ready"),"saved hall; night vision on");
                    if(!Files.isRegularFile(FILM.resolve("recording"))&&t-closedAt<550)return;
                    closedAt=t;filmPhase=2;return;
                }
                if(filmPhase==2){
                    int dt=t-closedAt;
                    if(dt<680 && dt%2==0){
                        if(dt<410){
                            double u=dt/410.0;
                            double a=Math.PI*(1.63+2*u);
                            cam.connection.teleport(X+22*Math.cos(a),231+3*Math.sin(u*6.283),Z+29*Math.sin(a),
                                    (float)(Math.toDegrees(a)-90),(float)(-5+9*Math.sin(u*6.283)));
                        }else{
                            double u=(dt-410)/270.0;
                            double y=197-246*Math.min(1,u*1.2);
                            cam.connection.teleport(X+19.5,y,Z+65.5,(float)(100+70*u),(float)(u<.75?72:((1-u)*100)));
                        }
                        return;
                    }
                    if(dt>=694){
                        Files.writeString(FILM.resolve("shot-done"),"movement capture complete");
                        closedAt=t;filmPhase=3;return;
                    }
                }
                if(filmPhase==3 && (Files.isRegularFile(FILM.resolve("capture-done")) || t-closedAt>340)){
                    restore();
                    done=true;closeClient=true;
                }
                return;
            }
            var job=chunks.get(index);
            if(ticket==null) {
                ticket=job;
                src.addRegionTicket(LOAD,job,0,job);
                if(src.getChunkNow(job.x,job.z)==null)
                    loading=src.getChunkFuture(job.x,job.z,ChunkStatus.FULL,true);
            }
            var actual=src.getChunkNow(job.x,job.z);
            if(actual==null) {
                if(loading!=null && loading.isDone()&&loading.join().orElse(null)==null)
                    throw new IllegalStateException("Target chunk unavailable "+job);
                if(loading==null) loading=src.getChunkFuture(job.x,job.z,ChunkStatus.FULL,true);
                return;
            }
            var edits=plan.get(job);
            int count=0;
            while(cursor<edits.size()&&count++<640){
                var edit=edits.get(cursor++);
                var at=edit.getKey();
                var state=edit.getValue();
                if(!placing){
                    int terrain=actual.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,at.getX()&15,at.getZ()&15);
                    minimumTerrain=Math.min(minimumTerrain,terrain);
                    minimumCover=Math.min(minimumCover,terrain-at.getY());
                    if(terrain-at.getY()<25)throw new IllegalStateException("Surface protection at "+at+" y="+terrain);
                    if(actual.getBlockEntity(at)!=null)throw new IllegalStateException("Existing block entity at "+at);
                    continue;
                }
                if(actual.getBlockState(at).is(Blocks.BEDROCK)){ continue; }
                if(!actual.getBlockState(at).equals(state)){
                    int flags=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("create")
                        ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
                    if(w.setBlock(at,state,flags))excavated++;else violations++;
                }
                inspected++;
            }
            if(cursor<edits.size())return;
            cursor=0;release(w);index++;
            if(!placing)return;
            if(index==1 || index%8==0 || index==chunks.size()){
                Files.writeString(DIR.resolve("progress.txt"),"chunks="+index+"/"+chunks.size()+" removed="+excavated+
                    " seals="+sealed+" drained="+water+" inspected="+inspected+" violations="+violations+"\n");
                LogUtils.getLogger().info("DWARF_SPIRAL WORK chunks={}/{} removed={} seals={} drained={} inspected={} violations={}",
                    index,chunks.size(),excavated,sealed,water,inspected,violations);
            }
            if(RESUME && index%6==0 && index<chunks.size())src.save(false);
            if(index==chunks.size() && !RESUME){
                restore();
                s.saveEverything(true,true,true);
                Files.writeString(DIR.resolve("result.txt"),"finished=true removed="+excavated+" seals="+sealed+
                    " drained="+water+" inspected="+inspected+" violations="+violations+" ticks="+(t-started)+"\n");
                LogUtils.getLogger().info("DWARF_SPIRAL COMPLETE removed={} seals={} violations={}",excavated,sealed,violations);
                done=true;
            }
        }catch(Exception ex){release(w);restore();done=true;closeClient=true;LogUtils.getLogger().error("DWARF_SPIRAL FAILED",ex);}
    }
    private static void release(ServerLevel w){
        if(ticket!=null)w.getChunkSource().removeRegionTicket(LOAD,ticket,0,ticket);
        ticket=null;loading=null;
    }
    private static void restore(){
        if(cam==null)return;
        if(cam.isAlive()){
            if(filmPhase>0){cam.removeEffect(MobEffects.NIGHT_VISION);if(oldNight!=null)cam.addEffect(oldNight);}
            cam.connection.teleport(home.x,home.y,home.z,yaw,pitch);cam.setGameMode(mode);
        }
        cam=null;
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class FinishClient{
        private static boolean oldHud,overridden;
        @SubscribeEvent public static void tick(ClientTickEvent.Post evt) {
            if(!ON||!RESUME)return;
            var mc=Minecraft.getInstance();
            if(!overridden&&Files.isRegularFile(FILM.resolve("ready"))){oldHud=mc.options.hideGui;mc.options.hideGui=true;overridden=true;}
            if(closeClient){if(overridden)mc.options.hideGui=oldHud;mc.stop();}
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        if(ON&&initialized){release(e.getServer().overworld());restore();}
    }
}
