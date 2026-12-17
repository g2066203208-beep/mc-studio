package dev.realwalkers.territory;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import dev.realwalkers.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Same original save; first working roster, with native recording from dawn to dawn. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class VillageDayOriginal {
 private static final TicketType<Long> TICKET=TicketType.create("godone_village_day",Long::compareTo);
 private static final Set<ChunkPos> tickets=new HashSet<>();
 private static final List<Walker> roster=new ArrayList<>();
 private static final BlockPos FARM=at(552,550), FIELD_BIN=at(552,538), FIELD_BIN_STAND=at(552,539);
 private static final BlockPos LANE_BIN=at(570,549), LANE_STAND=at(571,550);
 private static final BlockPos SHOP=at(824,583);
 private static final Path OUTPUT=Path.of("/tmp/godone-city-day/村民城-一日实机.mp4");
 private static final ArrayBlockingQueue<byte[]> frames=new ArrayBlockingQueue<>(20);
 private static volatile boolean recording,finished,encoded,failed;
 private static volatile long frameCount;
 private static ServerPlayer camera;private static Vec3 oldPosition;
 private static float yaw,pitch;private static GameType mode;
 private static long startGame,startWorld,lastCapture;private static int wait,shot=-1;
 private static boolean spawned,hideGui,hadHidden;
 private static BlockPos at(int x,int z){return new BlockPos(x,65,z);}
 private static boolean on(){return Boolean.getBoolean("godone.qa.villageDay");}
 private static boolean load(ServerLevel l,BlockPos p){
   var c=new ChunkPos(p);if(tickets.add(c))l.getChunkSource().addRegionTicket(TICKET,c,2,c.toLong());
   return l.getChunkSource().getChunkNow(c.x,c.z)!=null;
 }
 private static List<BlockPos> workrow(int z1,int z2){var x=new ArrayList<BlockPos>();for(int z=z1;z<=z2;z++)x.add(at(553,z));return x;}
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  var s=e.getServer();var l=s.overworld();if(!on()||finished||s.getTickCount()<120||l.players().isEmpty())return;
  if(!spawned){
   BlockPos[] survey={FARM,FIELD_BIN,FIELD_BIN_STAND,LANE_BIN,LANE_STAND,SHOP,at(570,553),at(538,569),at(588,569),at(828,569),at(570,552),at(539,569),at(587,569),at(827,569)};
   boolean ready=true;for(var p:survey)ready &= load(l,p);if(!ready)return;
   var gs=l.getEntitiesOfClass(Walker.class,new AABB(SHOP).inflate(8,4,8),w->w.getCustomName()!=null&&"黄金麦店掌柜".equals(w.getCustomName().getString()));
   if(gs.size()!=1&&wait++<380)return;
   if(gs.size()!=1){stop(l,"missing saved shopkeeper");return;}
   if(TownChunkRoster.survey(l)==0){stop(l,"no certified city chunks");return;}
   var f1=new TownResidentDay.Assignment("realm_001",TownResidentDay.Role.FARMER,at(570,553),at(570,552),FARM,at(551,550),FIELD_BIN_STAND,workrow(543,549),FIELD_BIN,FIELD_BIN);
   var f2=new TownResidentDay.Assignment("realm_001",TownResidentDay.Role.FARMER,at(538,569),at(539,569),at(552,552),at(552,553),FIELD_BIN_STAND,workrow(550,556),FIELD_BIN,FIELD_BIN);
   var port=new TownResidentDay.Assignment("realm_001",TownResidentDay.Role.PORTER,at(588,569),at(587,569),LANE_STAND,FIELD_BIN_STAND,at(573,550),List.of(),FIELD_BIN,LANE_BIN);
   var keeper=new TownResidentDay.Assignment("realm_001",TownResidentDay.Role.SHOPKEEPER,at(828,569),at(827,569),SHOP,at(823,585),at(825,589),List.of(),BlockPos.ZERO,BlockPos.ZERO);
   Walker actual=gs.getFirst();
   if(TownResidentDay.bind(l,actual,keeper))roster.add(actual);
   add(l,"农人·麦青",f1);add(l,"农人·禾田",f2);add(l,"货运工·顺路",port);
   if(roster.isEmpty()){stop(l,"no valid existing home/role bindings");return;}
   spawned=true;camera=l.players().getFirst();oldPosition=camera.position();yaw=camera.getYRot();pitch=camera.getXRot();mode=camera.gameMode.getGameModeForPlayer();
   camera.setGameMode(GameType.SPECTATOR);
   startWorld=(Math.floorDiv(l.getDayTime(),24000L)+1)*24000L;
   l.setDayTime(startWorld);startGame=l.getGameTime();
   System.out.println("GODONE_VILLAGE_DAY_RECORD_START roster="+roster.size()+" dayTime="+startWorld);
   try{startEncoder();recording=true;}catch(IOException x){stop(l,"recording encoder failed "+x);}
   return;
  }
  long elapsed=l.getGameTime()-startGame;
  if(failed){stop(l,"frame encoder failed");return;}
  if(elapsed>=24000){stop(l,"complete_dawn_to_dawn");return;}
  int who=(int)((elapsed/210)%roster.size());
  if(s.getTickCount()%20==0&&camera!=null){
   var w=roster.get(who);if(w.isAlive()&&!w.isRemoved()){
    var look=w.position().add(0,1.16,0);
    var eye=look.add(5.8,4.3,7.0);
    // Pull closer indoors rather than photographing through roofs.
    var hit=l.clip(new net.minecraft.world.level.ClipContext(look,eye,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,camera));
    if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)eye=hit.getLocation().lerp(look,.14);
    var d=look.subtract(eye);
    if(d.lengthSqr()>1){
     camera.connection.teleport(eye.x,eye.y-1.62,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)Math.toDegrees(Math.atan2(-d.y,d.horizontalDistance())),Set.of());
    }
   }
   if(who!=shot){shot=who;System.out.println("GODONE_VILLAGE_DAY_CAMERA elapsed="+elapsed+" resident="+w.getName().getString());}
  }
 }
 private static void add(ServerLevel l,String name,TownResidentDay.Assignment a){
  for(var w:l.getEntitiesOfClass(Walker.class,new AABB(a.homeStand()).inflate(2,1,2)))
   if(w.getCustomName()!=null&&name.equals(w.getCustomName().getString())&&TownResidentDay.bind(l,w,a)){roster.add(w);return;}
  var npc=Walkers.TYPE.get().create(l);if(npc==null||!TownResidentDay.bind(l,npc,a))return;
  npc.assignSocial("realm_001","reserved");npc.setCustomName(net.minecraft.network.chat.Component.literal(name));
  var p=a.homeStand();npc.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
  if(l.addFreshEntity(npc))roster.add(npc);else npc.discard();
 }
 private static void startEncoder()throws IOException{
  var pb=new ProcessBuilder("ffmpeg","-hide_banner","-y","-loglevel","warning","-f","image2pipe","-framerate","8","-vcodec","png","-i","pipe:0","-vf","scale=960:-2","-threads","1","-pix_fmt","yuv420p","-c:v","libx264","-preset","veryfast","-crf","24","-movflags","+faststart",OUTPUT.toString());
  pb.redirectError(Path.of("/tmp/godone-city-day/encoder.log").toFile());
  var process=pb.start();
  var writer=new Thread(()->{
   try(var out=new BufferedOutputStream(process.getOutputStream(),1<<20)){
    while(!finished||!frames.isEmpty()){var frame=frames.poll(200,TimeUnit.MILLISECONDS);if(frame!=null){out.write(frame);frameCount++;}}
   }catch(Exception x){failed=true;System.out.println("GODONE_DAY_ENCODER_ERROR "+x);}
   try{encoded=process.waitFor()==0;if(!encoded)failed=true;System.out.println("GODONE_DAY_VIDEO_WRITTEN frames="+frameCount+" ok="+encoded);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
  },"godone-life-mp4-writer");writer.setDaemon(true);writer.start();
 }
 @SubscribeEvent public static void render(RenderFrameEvent.Post e){
  if(!on())return;
  var m=Minecraft.getInstance();
  if(finished){if(hadHidden){m.options.hideGui=hideGui;hadHidden=false;}return;}
  if(!recording||m.player==null||m.level==null||m.screen!=null||m.getOverlay()!=null||frames.remainingCapacity()<1)return;
  long now=System.nanoTime();if(now-lastCapture<125_000_000L)return;lastCapture=now;
  if(!hadHidden){hideGui=m.options.hideGui;m.options.hideGui=true;hadHidden=true;}
  try(var image=Screenshot.takeScreenshot(m.getMainRenderTarget())){frames.offer(image.asByteArray());}
  catch(IOException ex){failed=true;System.out.println("GODONE_DAY_CAPTURE_ERROR "+ex);}
 }
 private static void stop(ServerLevel l,String why){
  if(finished)return;
  finished=true;recording=false;
  if(camera!=null){camera.setGameMode(mode);camera.connection.teleport(oldPosition.x,oldPosition.y,oldPosition.z,yaw,pitch,Set.of());}
  for(var c:tickets)l.getChunkSource().removeRegionTicket(TICKET,c,2,c.toLong());tickets.clear();
  System.out.println("GODONE_VILLAGE_DAY_RECORD_END reason="+why+" elapsed="+(spawned?l.getGameTime()-startGame:0)+" worldTicks="+(spawned?l.getDayTime()-startWorld:0)+" roster="+roster.size());
  if(l.getServer().isRunning())l.getServer().saveEverything(true,false,true);
 }
 @SubscribeEvent public static void shutdown(ServerStoppingEvent e){if(on())stop(e.getServer().overworld(),"server stopped");}
}
