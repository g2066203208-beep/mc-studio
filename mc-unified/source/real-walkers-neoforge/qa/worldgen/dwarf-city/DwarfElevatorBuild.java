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
public final class DwarfElevatorBuild {
    private static final boolean ON=Boolean.getBoolean("godone.dwarfElevatorBuild");
    private static final Path ARM=Path.of(".dwarf-ascent"), DIR=Path.of("evidence/dwarf-ascent-658");
    private static final int X=DwarfElevatorPlan.X,Y=DwarfElevatorPlan.HIGH,Z=DwarfElevatorPlan.Z,FLOOR=DwarfElevatorPlan.LOW,RX=12,RY=220,RZ=27;
    private static final TicketType<ChunkPos> LOAD=TicketType.create("godone_dwarf_hall",Comparator.comparingLong(ChunkPos::toLong),1000);
    private static final List<ChunkPos> chunks=new ArrayList<>();
    private static final BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
    private static ChunkPos ticket;
    private static CompletableFuture<ChunkResult<ChunkAccess>> loading;
    private static int index,cursor,pass,started,closedAt;
    private static final boolean RESUME=true;
    private static java.util.Map<ChunkPos, List<java.util.Map.Entry<BlockPos,net.minecraft.world.level.block.state.BlockState>>> plan;
    private static net.minecraft.world.entity.Entity elevator;
    private static Object column;
    private static long travelAt;
    private static int warmup;
    private static int minimumTerrain=Integer.MAX_VALUE, minimumCover=Integer.MAX_VALUE;
    private static boolean placing;
    private static final Path RESUME_FILE=DIR.resolve("resume.tsv");
    private static final Path FILM=Path.of(System.getProperty("godone.dwarfFilm","evidence/dwarf-ascent-658"));
    private static long lastEdit;
    private static volatile boolean closeClient;
    private static int filmPhase;
    private static MobEffectInstance oldNight;
    private static long excavated,sealed,water,inspected,violations;
    private static boolean done, initialized;
    private static ServerPlayer cam;
    private static Vec3 home; private static GameType mode; private static float yaw,pitch;

    private DwarfElevatorBuild() {}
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
                plan=DwarfElevatorPlan.build().entrySet().stream().collect(java.util.stream.Collectors.groupingBy(e->new ChunkPos(e.getKey())));
                chunks.addAll(plan.keySet());
                Files.createDirectories(FILM);
                s.getPlayerList().setViewDistance(6);
                s.getPlayerList().setSimulationDistance(4);
                chunks.sort(Comparator.comparingLong(c->(long)(c.getMiddleBlockX()-X)*(c.getMiddleBlockX()-X)
                            +(long)(c.getMiddleBlockZ()-Z)*(c.getMiddleBlockZ()-Z)));
                cam.setGameMode(GameType.SPECTATOR);
                cam.connection.teleport(X+.5,FLOOR+3,Z-8.5,0,6);
                started=t;initialized=true;
                LogUtils.getLogger().info("DWARF_ASCENT ARMED chunks={} bounds x={} y={} z={} floor={}",
                    chunks.size(), X,Y,Z,FLOOR);
            }
            var src=w.getChunkSource();
            if(index>=chunks.size()&&!placing){
                Files.writeString(DIR.resolve("preflight.txt"),"min_surface="+minimumTerrain+" min_terrain_cover="+minimumCover+" chunks="+chunks.size()+"\n");
                LogUtils.getLogger().info("DWARF_ASCENT PREFLIGHT surface={} cover={} chunks={}",minimumTerrain,minimumCover,chunks.size());
                placing=true; index=0;
            }
            if(index>=chunks.size()){
                if(!RESUME){done=true;restore();return;}
                var pulley=w.getBlockEntity(DwarfElevatorPlan.HOIST);
                if(pulley==null)throw new IllegalStateException("Native hoist is missing");
                if(filmPhase==0){
                    src.save(true);
                    oldNight=cam.getEffect(MobEffects.NIGHT_VISION);
                    if(oldNight!=null)oldNight=new MobEffectInstance(oldNight);
                    cam.removeEffect(MobEffects.NIGHT_VISION);
                    cam.connection.teleport(X+.5,FLOOR+2,Z-7.5,0,6);
                    var motor=w.getBlockEntity(DwarfElevatorPlan.DRIVE);
                    var stock=motor.getClass().getField("generatedSpeed").get(motor);
                    stock.getClass().getMethod("setValue",int.class).invoke(stock,128);
                    Class<?> glue=Class.forName("com.simibubi.create.content.contraptions.glue.SuperGlueEntity");
                    var box=(net.minecraft.world.phys.AABB)glue.getMethod("span",BlockPos.class,BlockPos.class)
                        .invoke(null,new BlockPos(X-1,FLOOR,Z-1),new BlockPos(X+1,FLOOR+1,Z+1));
                    w.addFreshEntity((net.minecraft.world.entity.Entity)glue.getConstructor(net.minecraft.world.level.Level.class,net.minecraft.world.phys.AABB.class).newInstance(w,box));
                    for(int h:new int[]{FLOOR,Y}){
                        var c=w.getBlockEntity(new BlockPos(X+2,h+1,Z));
                        if(c==null)throw new IllegalStateException("Missing landing contact");
                        c.getClass().getMethod("updateName",String.class,String.class).invoke(c,h==FLOOR?"CITY":"TOP",h==FLOOR?"Dwarf City Hall":"Highland Transfer");
                    }
                    Files.writeString(DIR.resolve("built.txt"),"native machinery and both landings written; testing required");
                    closedAt=t;filmPhase=1;return;
                }
                if(filmPhase==1){
                    float speed=((Number)pulley.getClass().getMethod("getSpeed").invoke(pulley)).floatValue();
                    if(speed==0&&t-closedAt<120)return;
                    if(speed==0)throw new IllegalStateException("Native hoist has no rotation");
                    LogUtils.getLogger().info("DWARF_ASCENT ROTATION {}",speed);
                    pulley.getClass().getMethod("clicked").invoke(pulley);
                    closedAt=t;filmPhase=2;return;
                }
                if(filmPhase==2){
                    elevator=(net.minecraft.world.entity.Entity)pulley.getClass().getMethod("getAttachedContraption").invoke(pulley);
                    if(elevator==null&&t-closedAt<150)return;
                    if(elevator==null)throw new IllegalStateException("Native cage did not assemble");
                    var assembly=elevator.getClass().getMethod("getContraption").invoke(elevator);
                    var seats=(java.util.List<?>)assembly.getClass().getMethod("getSeats").invoke(assembly);
                    if(seats.isEmpty())throw new IllegalStateException("Native cage has no captured seat");
                    var target=w.getBlockEntity(DwarfElevatorPlan.UPPER_CALL);
                    column=getColumn(w,target);
                    Files.writeString(FILM.resolve("ready"),"native cage assembled and camera at lower landing");
                    closedAt=t;filmPhase=3;return;
                }
                if(filmPhase==3){
                    if(!Files.isRegularFile(FILM.resolve("recording"))&&t-closedAt<420)return;
                    cam.setGameMode(GameType.CREATIVE);
                    cam.connection.teleport(X-.5,FLOOR+2,Z+1.5,0,3);
                    elevator.getClass().getMethod("addSittingPassenger",net.minecraft.world.entity.Entity.class,int.class)
                        .invoke(elevator,cam,0);
                    if(cam.getVehicle()!=elevator)throw new IllegalStateException("Player did not board native cage");
                    column.getClass().getMethod("target",int.class).invoke(column,Y+1);
                    travelAt=t;filmPhase=4;
                    LogUtils.getLogger().info("DWARF_ASCENT BOARDED y={} target={}",elevator.getY(),Y+1);
                    return;
                }
                if(filmPhase==4){
                    if(cam.getVehicle()!=elevator)throw new IllegalStateException("Passenger detached before arrival");
                    if((t-travelAt)%100==0)LogUtils.getLogger().info("DWARF_ASCENT TRAVEL cage={} rider={}",elevator.getY(),cam.getY());
                    if(elevator.getY()<Y-.12 && t-travelAt<2400)return;
                    if(elevator.getY()<Y-.12)throw new IllegalStateException("Native lift did not reach upper landing y="+elevator.getY());
                    cam.stopRiding();
                    cam.connection.teleport(X+.5,Y+1.01,Z-6.5,180,4);
                    Files.writeString(DIR.resolve("result.txt"),"native elevator passenger ride passed deck="+elevator.getY()+" rise="+(Y-FLOOR)+" ticks="+(t-travelAt)+" edits="+excavated+"\n");
                    LogUtils.getLogger().info("DWARF_ASCENT ARRIVED native cage={} ride ticks={}",elevator.getY(),t-travelAt);
                    closedAt=t;filmPhase=5;return;
                }
                if(filmPhase==5&&t-closedAt>=110){
                    Files.writeString(FILM.resolve("shot-done"),"arrival capture complete");
                    filmPhase=6;closedAt=t;return;
                }
                if(filmPhase==6&&(Files.isRegularFile(FILM.resolve("capture-done"))||t-closedAt>340)){
                    var c=w.getBlockEntity(new BlockPos(X+2,FLOOR+1,Z));
                    getColumn(w,c).getClass().getMethod("target",int.class).invoke(column,FLOOR+1);
                    src.save(true);restore();done=true;closeClient=true;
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
                    if(at.getY()<FLOOR-1 || at.getY()>DwarfElevatorPlan.PULLEY+2)
                        throw new IllegalStateException("Shaft design bounds at "+at);
                    if(at.getY()==FLOOR&& Math.abs(at.getX()-X)<=1 && Math.abs(at.getZ()-Z)<=1 && terrain<Y-28)
                        throw new IllegalStateException("Upper landing needs structural redesign at "+at);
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
                LogUtils.getLogger().info("DWARF_ASCENT WORK chunks={}/{} removed={} seals={} drained={} inspected={} violations={}",
                    index,chunks.size(),excavated,sealed,water,inspected,violations);
            }
            if(RESUME && index%6==0 && index<chunks.size())src.save(false);
            if(index==chunks.size() && !RESUME){
                restore();
                s.saveEverything(true,true,true);
                Files.writeString(DIR.resolve("result.txt"),"finished=true removed="+excavated+" seals="+sealed+
                    " drained="+water+" inspected="+inspected+" violations="+violations+" ticks="+(t-started)+"\n");
                LogUtils.getLogger().info("DWARF_ASCENT COMPLETE removed={} seals={} violations={}",excavated,sealed,violations);
                done=true;
            }
        }catch(Exception ex){release(w);restore();done=true; if(Files.isRegularFile(FILM.resolve("recording")))try{Files.writeString(FILM.resolve("shot-done"),"test stopped: "+ex);}catch(java.io.IOException ignored){}closeClient=true;LogUtils.getLogger().error("DWARF_ASCENT FAILED",ex);}
    }
    private static Object getColumn(ServerLevel w,Object c)throws Exception{
        Object cc=c.getClass().getField("columnCoords").get(c);
        if(cc==null)throw new IllegalStateException("Contact has no registered column");
        Class<?> col=Class.forName("com.simibubi.create.content.contraptions.elevator.ElevatorColumn");
        return col.getMethod("get",net.minecraft.world.level.LevelAccessor.class,cc.getClass()).invoke(null,w,cc);
    }
    private static void release(ServerLevel w){
        if(ticket!=null)w.getChunkSource().removeRegionTicket(LOAD,ticket,0,ticket);
        ticket=null;loading=null;
    }
    private static void restore(){
        if(cam==null)return;
        if(cam.isAlive()){
            cam.stopRiding();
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
