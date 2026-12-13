package dev.aeroprobe;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="aeroprobe")
public final class QichengConvoyQa {
  private static final Path ARM=Path.of(".qicheng-convoy"), OUT=Path.of("evidence/qicheng-convoy-proof.txt");
  private static final Path CAMERA_READY=Path.of(".qicheng-convoy.camera"), RECORDING=Path.of(".qicheng-convoy.recording");
  private static final BlockPos A=new BlockPos(-4046,95,12315), B=new BlockPos(-4046,95,12334);
  private static int phase, start, launched;
  private static ServerPlayer p;
  private static Object r, da, db, ra, rb;
  private static Class<?> registry, dock;
  private static Container ca, cb;
  private static GameType original;
  private static boolean wasFlying, couldFly, wasInvulnerable;
  private static Vec3 oldPosition;
  private static float oldYaw, oldPitch;
  private static Vec3 origin, prev;
  private static Entity wagon;
  private static double travel,maxStep;
  private static long originalDay, originalGame;
  private static int clear, rain;
  private static boolean raining, thunder;
  private static boolean filmed;
  private static volatile boolean clientScene, cameraPositioned;
  private static volatile int clearFrames;
  private static int destWheatBefore, homeCarrotsBefore;
  @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
  public static final class CameraReady {
    @SubscribeEvent public static void frame(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
      if(!Boolean.getBoolean("realwalkers.qichengConvoyQa"))return;
      var mc=net.minecraft.client.Minecraft.getInstance();
      clientScene=mc.player!=null&&mc.level!=null&&mc.screen==null;
      boolean visible=clientScene&&cameraPositioned&&
           Math.abs(mc.player.getX()+4032.5)<0.7&&Math.abs(mc.player.getY()-100.0)<0.7&&Math.abs(mc.player.getZ()-12324.5)<0.7&&
           mc.level.getChunkSource().hasChunk(A.getX()>>4,A.getZ()>>4)&&
           mc.level.getChunkSource().hasChunk(B.getX()>>4,B.getZ()>>4)&&
           mc.levelRenderer.isSectionCompiled(A.below())&&mc.levelRenderer.isSectionCompiled(B.below())&&
           mc.levelRenderer.countRenderedSections()>=24;
      clearFrames=visible?Math.min(100,clearFrames+1):0;
    }
  }
  private static Object call(Object o,String n,Class<?>[] a,Object... args)throws Exception{
    return o.getClass().getMethod(n,a).invoke(o,args);
  }
  private static void place(ServerLevel w, BlockPos q) {
    if(!w.getBlockState(q).isAir()||!w.getBlockState(q.west()).isAir()||
      !w.getBlockState(q.below()).isCollisionShapeFullBlock(w,q.below())||
      !w.getBlockState(q.west().below()).isCollisionShapeFullBlock(w,q.west().below()))
      throw new IllegalStateException("QA dock position not a clear paved site: "+q);
  }
  private static void camera(ServerPlayer p,Vec3 target){
    var v=target.add(13.0,5.0,-0.5);
    double dx=target.x-v.x,dz=target.z-v.z,dy=target.y+1-v.y-1.62;
    p.connection.teleport(v.x,v.y,v.z,(float)Math.toDegrees(Math.atan2(-dx,dz)),(float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
  }
  private static int stock(Container c,Item item){
    int total=0;
    for(int i=0;i<c.getContainerSize();i++)if(c.getItem(i).is(item))total+=c.getItem(i).getCount();
    return total;
  }
  @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
    if(phase==9||!Boolean.getBoolean("realwalkers.qichengConvoyQa")||(phase!=4&&!Files.isRegularFile(ARM)))return;
    var s=ev.getServer();var w=s.overworld();int t=s.getTickCount();
    if(s.isDedicatedServer()||s.getPlayerCount()!=1||t<100||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
    try {
      if(phase==0){
        if(!clientScene)return;
        if(s.getPlayerList().getPlayers().getFirst().serverLevel()!=w)return;
        p=s.getPlayerList().getPlayers().getFirst(); original=p.gameMode.getGameModeForPlayer();
        if(p.isPassenger())p.stopRiding();
        oldPosition=p.position();oldYaw=p.getYRot();oldPitch=p.getXRot();
        var a=p.getAbilities();
        wasFlying=a.flying;couldFly=a.mayfly;wasInvulnerable=a.invulnerable;
        a.mayfly=true;a.flying=true;a.invulnerable=true;p.onUpdateAbilities();
        originalDay=w.getDayTime();originalGame=w.getGameTime();
        var weather=s.getWorldData().overworldData(); clear=weather.getClearWeatherTime();rain=weather.getRainTime();
        raining=weather.isRaining();thunder=weather.isThundering();
        w.setDayTime(3500);w.setWeatherParameters(2400,0,false,false);
        camera(p,Vec3.atBottomCenterOf(A).lerp(Vec3.atBottomCenterOf(B),.5));
        cameraPositioned=true;start=t;phase=1;return;
      }
      if(phase==1&&clearFrames>=45&&t-start>=100){
        registry=Class.forName("com.warborn.caravansconvoys.trade.DockRegistry");
        dock=Class.forName("com.warborn.caravansconvoys.block.CaravanDockBlockEntity");
        var block=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("caravansconvoys:caravan_dock"));
        var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse("trotting_wagons:conestoga_wagon"));
        if(block==Blocks.AIR||item==Items.AIR)throw new IllegalStateException("dock or covered wagon not registered");
        if(w.getBlockState(A).isAir()&&w.getBlockState(B).isAir()){
          place(w,A); place(w,B);
          w.setBlockAndUpdate(A.west(),Blocks.CHEST.defaultBlockState());
          w.setBlockAndUpdate(B.west(),Blocks.CHEST.defaultBlockState());
          w.setBlockAndUpdate(A,block.defaultBlockState());
          w.setBlockAndUpdate(B,block.defaultBlockState());
        } else {
          if(!Files.isRegularFile(OUT)||!w.getBlockState(A).is(block)||!w.getBlockState(B).is(block)||
            !w.getBlockState(A.west()).is(Blocks.CHEST)||!w.getBlockState(B.west()).is(Blocks.CHEST))
            throw new IllegalStateException("QA won't alter unmarked docks");
          for(BlockPos q:List.of(A,B)){
            Object owner=call(w.getBlockEntity(q),"getOwner",new Class<?>[]{});
            if(!p.getUUID().equals(owner))throw new IllegalStateException("QA dock not owned by same test player");
          }
        }
        da=w.getBlockEntity(A);db=w.getBlockEntity(B);
        ca=(Container)w.getBlockEntity(A.west());cb=(Container)w.getBlockEntity(B.west());
        ca.setItem(0,new ItemStack(Items.WHEAT,64));ca.setItem(1,new ItemStack(Items.WHEAT,16));
        cb.setItem(0,new ItemStack(Items.CARROT,64));cb.setItem(1,new ItemStack(Items.CARROT,16));
        r=registry.getMethod("get",ServerLevel.class).invoke(null,w);
        for(int i=0;i<2;i++){
          BlockPos q=i==0?A:B;
          Object de=i==0?da:db;
          call(de,"setOwner",new Class<?>[]{UUID.class},p.getUUID());
          call(r,"claim",new Class<?>[]{ServerLevel.class,BlockPos.class,UUID.class,String.class},w,q,p.getUUID(),p.getGameProfile().getName());
          var rec=call(r,"record",new Class<?>[]{BlockPos.class},q);
          rec.getClass().getField("selfTrade").setBoolean(rec,true);
          call(de,"setOfferSamples",new Class<?>[]{ItemStack.class,ItemStack.class},new ItemStack(i==0?Items.WHEAT:Items.CARROT,16),new ItemStack(i==0?Items.CARROT:Items.WHEAT,16));
          rec.getClass().getField("exportId").set(rec,i==0?"minecraft:wheat":"minecraft:carrot");
          rec.getClass().getField("wantId").set(rec,i==0?"minecraft:carrot":"minecraft:wheat");
          rec.getClass().getField("exportAmt").setInt(rec,16);
          rec.getClass().getField("wantAmt").setInt(rec,16);
          if(i==0)ra=rec;else rb=rec;
        }
        if(!ra.getClass().getField("operating").getBoolean(ra))
          ((Container)call(da,"wagonSlot",new Class<?>[]{})).setItem(0,new ItemStack(item));
        call(r,"setDirty",new Class<?>[]{});
        destWheatBefore=stock(cb,Items.WHEAT);homeCarrotsBefore=stock(ca,Items.CARROT);
        Files.writeString(OUT,"READY: native docks, initial destination wheat="+destWheatBefore+
            ", initial home carrots="+homeCarrotsBefore+"\n");
        Files.writeString(CAMERA_READY,"Terrace, both docks and camera ready\n");
        start=0;phase=2;return;
      }
      if(phase==2&&Files.isRegularFile(RECORDING)&&clearFrames>=45){
        if(start==0){
          p.displayClientMessage(Component.literal("Qicheng | Covered wagon: wheat outbound, carrots on return"),false);
          start=t;return;
        }
        if(t-start<50)return;
        var types=new Class<?>[]{ServerLevel.class,BlockPos.class,dock,ServerPlayer.class};
        var ok=ra.getClass().getField("operating").getBoolean(ra)||Boolean.TRUE.equals(call(r,"startOperation",types,w,A,da,p));
        if(!Boolean.TRUE.equals(ok))throw new IllegalStateException("native depot did not deploy");
        var dispatch=call(r,"forceTrade",types,w,A,da,p);
        Files.writeString(OUT,"Native start="+ok+", force trade="+dispatch+"\n",StandardOpenOption.APPEND);
        launched=t;phase=3;return;
      }
      if(phase==3){
        if(wagon==null){
          var carts=w.getEntities((Entity)null,new AABB(A).inflate(20),e->BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("trotting_wagons"));
          if(!carts.isEmpty())wagon=carts.getFirst();
        }
        if(wagon!=null){
          var q=wagon.position();
          if(origin==null){origin=q;prev=q;}
          double step=q.distanceTo(prev);prev=q;travel+=step;maxStep=Math.max(maxStep,step);

          if(!filmed&&travel>=3&&wagon.getPassengers().stream().anyMatch(e->BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("caravansconvoys"))){
            filmed=true;
            Files.writeString(OUT,"Native coach seated and covered wagon in motion.\n",StandardOpenOption.APPEND);
          }
        }
        int dest=stock(cb,Items.WHEAT)-destWheatBefore, returned=stock(ca,Items.CARROT)-homeCarrotsBefore;
        if(dest>=16&&returned>=16&&travel>=12&&t-launched>=280||t-launched>1500){
          p.displayClientMessage(Component.literal("Delivered: "+dest+" wheat / Returned: "+returned+" carrots"),false);
          Files.writeString(OUT,"RESULT delivered="+dest+" returned="+returned+" travel="+travel+" maxTickDisplacement="+maxStep+" coachInMotion="+filmed+" entity="+(wagon==null?"none":BuiltInRegistries.ENTITY_TYPE.getKey(wagon.getType()))+"\n",StandardOpenOption.APPEND);
          start=t;phase=4;
        }
      }
      if(phase==4&&t-start>=65){restore(w);phase=9;}
    }catch(Exception ex){
      try{ Files.writeString(OUT,"FAIL "+ex+" cause="+ex.getCause()+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND); }catch(Exception ignored){}
      com.mojang.logging.LogUtils.getLogger().error("QICHENG_CONVOY trial stopped",ex);
      if(p!=null&&original!=null)restore(w); phase=9;
    }
  }
  private static void restore(ServerLevel w){
    w.setDayTime(originalDay+Math.max(0,w.getGameTime()-originalGame));
    w.setWeatherParameters(clear,rain,raining,thunder);
    if(oldPosition!=null)p.connection.teleport(oldPosition.x,oldPosition.y,oldPosition.z,oldYaw,oldPitch);
    var a=p.getAbilities();a.flying=wasFlying;a.mayfly=couldFly;a.invulnerable=wasInvulnerable;p.onUpdateAbilities();
  }
  @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent ev){
    if(p!=null&&original!=null&&phase<9)restore(ev.getServer().overworld());
  }
}
