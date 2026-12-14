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
public final class DwarfGrandMineBuild {
    private static final boolean ON=Boolean.getBoolean("godone.dwarfGrandMineBuild");
    private static final Path ARM=Path.of(".dwarf-grand-mine"), DIR=Path.of("evidence/dwarf-grand-mine-657");
    private static final int X=-8608,Y=92,Z=8864,FLOOR=-63,RX=138,RY=105,RZ=131;
    private static final TicketType<ChunkPos> LOAD=TicketType.create("godone_dwarf_hall",Comparator.comparingLong(ChunkPos::toLong),1000);
    private static final List<ChunkPos> chunks=new ArrayList<>();
    private static final BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
    private static ChunkPos ticket;
    private static CompletableFuture<ChunkResult<ChunkAccess>> loading;
    private static int index,cursor,pass,started,closedAt;
    private static final boolean RESUME=true;
    private static final Path RESUME_FILE=DIR.resolve("resume.tsv");
    private static final Path FILM=Path.of(System.getProperty("godone.dwarfFilm","evidence/dwarf-grand-mine-657"));
    private static long lastEdit;
    private static volatile boolean closeClient;
    private static int filmPhase;
    private static MobEffectInstance oldNight;
    private static long excavated,sealed,water,inspected,violations,veins,lake,lamps;
    private static java.util.Map<BlockPos,net.minecraft.world.level.block.state.BlockState> keep;
    private static java.util.Map<ChunkPos,java.util.List<java.util.Map.Entry<BlockPos,net.minecraft.world.level.block.state.BlockState>>> access;
    private static boolean done, initialized;
    private static ServerPlayer cam;
    private static Vec3 home; private static GameType mode; private static float yaw,pitch;

    private DwarfGrandMineBuild() {}
    private static boolean interior(int x,int y,int z){return DwarfGrandMineShape.hollow(x,y,z);}
    private static boolean shell(int x,int y,int z){return DwarfGrandMineShape.rockShell(x,y,z);}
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
                keep=new java.util.HashMap<>(DwarfWallSpiralPlan.build());
                keep.putAll(DwarfDistrictPlan.build());
                access=DwarfGrandMineAccess.build().entrySet().stream().collect(java.util.stream.Collectors.groupingBy(e->new ChunkPos(e.getKey())));
                for(int cx=(X-RX)>>4;cx<=(X+RX)>>4;cx++)
                    for(int cz=(Z-RZ)>>4;cz<=(Z+RZ)>>4;cz++) {
                        int nx=Math.clamp(X,cx*16,cx*16+15),nz=Math.clamp(Z,cz*16,cz*16+15);
                        if(Math.pow((nx-X)/137.0,2)+Math.pow((nz-Z)/130.0,2)<=1.35)chunks.add(new ChunkPos(cx,cz));
                    }
                Files.createDirectories(FILM);
                s.getPlayerList().setViewDistance(5);
                s.getPlayerList().setSimulationDistance(4);
                for(var a:access.keySet())if(!chunks.contains(a))chunks.add(a);
                chunks.sort(Comparator.comparingLong(c->(long)(c.getMiddleBlockX()-X)*(c.getMiddleBlockX()-X)
                            +(long)(c.getMiddleBlockZ()-Z)*(c.getMiddleBlockZ()-Z)));
                cam.setGameMode(GameType.SPECTATOR);
                cam.connection.teleport(X+.5,Y+2,Z+.5,0,0);
                started=t;initialized=true;
                LogUtils.getLogger().info("DWARF_GRAND_MINE ARMED chunks={} bounds x={} y={} z={} floor={}",
                    chunks.size(), X,Y,Z,FLOOR);
            }
            var src=w.getChunkSource();
            if(index>=chunks.size()){
                if(!RESUME){done=true;restore();return;}
                if(filmPhase==0){
                    // Flush the edited overworld from the construction location; do not
                    // start a cold teleport right before the save.
                    src.save(true);
                    Files.writeString(DIR.resolve("result.txt"),"finished=true resumed="+chunks.size()+" removed="+excavated+
                        " seals="+sealed+" drained="+water+" ore="+veins+" lake="+lake+" lamps="+lamps+" inspected="+inspected+" violations="+violations+"\n");
                    LogUtils.getLogger().info("DWARF_GRAND_MINE CHECKPOINT resumed={} removed={} violations={}",chunks.size(),excavated,violations);
                    oldNight=cam.getEffect(MobEffects.NIGHT_VISION);
                    if(oldNight!=null)oldNight=new MobEffectInstance(oldNight);
                    cam.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,850,0,false,false,false));
                    cam.connection.teleport(X-18,198,Z+44,87,61);
                    closedAt=t;filmPhase=1;return;
                }
                if(filmPhase==1 && t-closedAt>=220){
                    Files.writeString(FILM.resolve("ready"),"saved hall; night vision on");
                    if(!Files.isRegularFile(FILM.resolve("recording"))&&t-closedAt<540)return;
                    closedAt=t;filmPhase=2;return;
                }
                if(filmPhase==2){
                    int dt=t-closedAt;
                    if(dt<560 && dt%2==0){
                        if(dt<205){
                            double u=dt/205.0;
                            cam.connection.teleport(X-35-u*3,194-110*u,Z+43,87,(float)(61-24*u));
                        }else{
                            double u=(dt-205)/355.0;
                            cam.connection.teleport(X-38+77*u,84-118*u,Z+43-43*u,
                                (float)(-68-63*u),(float)(14+30*u));
                        }
                        return;
                    }
                    if(dt>=580){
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
            int ymin=FLOOR-1,ymax=DwarfGrandMineShape.MAX, total=256*(ymax-ymin+1);
            long until=System.nanoTime()+13_000_000L;
            int used=0;
            int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
            while(cursor<total && used++<17000 && (used<64 || System.nanoTime()<until)){
                int x=job.getMinBlockX()+(cursor&15),z=job.getMinBlockZ()+((cursor>>4)&15),y=ymin+(cursor>>8);
                cursor++;
                boolean aperture=interior(x,y,z);
                if(pass==0?!shell(x,y,z):!aperture)continue;
                p.set(x,y,z);
                var authored=keep.get(p);
                if((y>174&&authored!=null&&!authored.isAir())||actual.getBlockEntity(p)!=null)continue;
                var old=actual.getBlockState(p);
                if(old.is(Blocks.BEDROCK))continue;
                boolean wet=!old.getFluidState().isEmpty();
                if(pass==0){
                    var ore=DwarfOreVeins.oreAt(x,y>=82?y+144:y,z,old,w.getSeed()+41);
                    if(y>4&&ore!=null&&(ore.is(Blocks.DIAMOND_ORE)||ore.is(Blocks.DEEPSLATE_DIAMOND_ORE))) {
                        ore=old.is(Blocks.STONE)?Blocks.GOLD_ORE.defaultBlockState():Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState();
                    }
                    if(ore!=null&&w.setBlock(p,ore,flags)){veins++;continue;}
                    if(DwarfGrandMineShape.lampAt(x,y,z)&&w.setBlock(p,Blocks.OCHRE_FROGLIGHT.defaultBlockState(),flags)){lamps++;continue;}
                    if(old.isAir()||wet||!old.blocksMotion()){
                        Block material=(y<8?Blocks.DEEPSLATE: Blocks.STONE);
                        if(w.setBlock(p,material.defaultBlockState(),flags))sealed++;
                    }
                }else if(pass==1){
                    if(DwarfGrandMineShape.lakeAt(x,y,z)){
                        var fill=DwarfGrandMineShape.lampAt(x,y,z)?Blocks.PEARLESCENT_FROGLIGHT:Blocks.WATER;
                        if(!old.is(fill)&&w.setBlock(p,fill.defaultBlockState(),flags)){if(fill==Blocks.WATER)lake++;else lamps++;}
                    }else if(!old.isAir()&&w.setBlock(p,Blocks.AIR.defaultBlockState(),flags)){
                        excavated++;if(wet)water++;
                    }
                }else{
                    inspected++;
                    if(!old.isAir()&&!(DwarfGrandMineShape.lakeAt(x,y,z)&&(old.is(Blocks.WATER)||old.is(Blocks.PEARLESCENT_FROGLIGHT))))violations++;
                }
            }
            if(cursor<total)return;
            cursor=0;
            if(pass==0){
                // Seal this chunk's boundary before its interior is opened.
                pass=1; return;
            }
            if(pass==1){
                pass=2; return;
            }
            for(var e:access.getOrDefault(job,java.util.List.of())){
                var at=e.getKey();
                var old=actual.getBlockState(at);
                var protectedState=keep.get(at);
                if(old.is(Blocks.BEDROCK)||actual.getBlockEntity(at)!=null||
                        at.getY()>180&&protectedState!=null&&!protectedState.isAir())continue;
                if(!old.equals(e.getValue()))w.setBlock(at,e.getValue(),flags);
            }
            pass=0;release(w);index++;
            if(index==1 || index%8==0 || index==chunks.size()){
                Files.writeString(DIR.resolve("progress.txt"),"chunks="+index+"/"+chunks.size()+" removed="+excavated+
                    " seals="+sealed+" drained="+water+" ore="+veins+" lake="+lake+" lamps="+lamps+" inspected="+inspected+" violations="+violations+"\n");
                LogUtils.getLogger().info("DWARF_GRAND_MINE WORK chunks={}/{} removed={} seals={} drained={} inspected={} violations={}",
                    index,chunks.size(),excavated,sealed,water,inspected,violations);
            }
            if(RESUME && index%4==0 && index<chunks.size())src.save(false);
            if(index==chunks.size() && !RESUME){
                restore();
                s.saveEverything(true,true,true);
                Files.writeString(DIR.resolve("result.txt"),"finished=true removed="+excavated+" seals="+sealed+
                    " drained="+water+" inspected="+inspected+" violations="+violations+" ticks="+(t-started)+"\n");
                LogUtils.getLogger().info("DWARF_GRAND_MINE COMPLETE removed={} seals={} violations={}",excavated,sealed,violations);
                done=true;
            }
        }catch(Exception ex){release(w);restore();done=true;closeClient=true;LogUtils.getLogger().error("DWARF_GRAND_MINE FAILED",ex);}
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
