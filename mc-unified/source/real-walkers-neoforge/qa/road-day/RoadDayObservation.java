package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Read-only camera track and optional authored rest fixtures. No scripted traveler animation. */
@EventBusSubscriber(modid="aeroprobe")
public final class RoadDayObservation {
    static final boolean ON=Boolean.getBoolean("godone.roadDayObservation");
    static final Path OUT=Path.of(System.getProperty("godone.roadDayDir","evidence/godone-road-one-day"));
    static final Vec3 SITE=new Vec3(-8554.5,125,12465.5);
    static final int DAY=24000;
    static final boolean FIXED=Boolean.getBoolean("godone.roadFixedSide");
    // Surveyed stable shoulder: slab/stone deck runs east-west around z=12482.
    static final Vec3 SHOULDER=new Vec3(-8588.5,126.0,12490.5);
    static final float SIDE_YAW=180.0f, SIDE_PITCH=13.0f;
    static volatile boolean ready,rolling,ending;
    static ServerPlayer watcher;
    static Vec3 home;
    static float yaw,pitch;
    static boolean flying;
    static long base,oldDay,oldGame,started;
    static int warm;
    static boolean wagonBoarded;
    static Vec3 wagonStart;
    static final UUID WAGON=UUID.fromString("9a7dca7e-39bf-465f-a684-18db3071adb3");
    static final UUID DRIVER=UUID.fromString("acb1d2dc-8e20-4e3c-b430-a23dabe93126");
    static final Set<String> observed=new HashSet<>();
    static final int[][] FIXTURES={

        {-8521,125,12436,0},{-8519,125,12435,1},
        {-8566,125,12483,0},{-8564,125,12484,1},
        {-8589,125,12487,0},{-8591,125,12490,1}
    };

    private static String id(Entity e){return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();}
    private static void out(String name,String line) throws java.io.IOException {
        Files.writeString(OUT.resolve(name),line+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        if(!ON||e.getServer().getPlayerCount()!=1)return;
        if(ending){if(Files.exists(OUT.resolve("capture-done")))restore(e.getServer().overworld());return;}
        var s=e.getServer(); var l=s.overworld();
        try{
            if(watcher==null){
                if(++warm<25)return;
                watcher=s.getPlayerList().getPlayers().getFirst();
                if(watcher.serverLevel()!=l||!watcher.isCreative())throw new IllegalStateException("Only the existing creative observer may run the observation");
                Files.createDirectories(OUT);
                home=watcher.position(); yaw=watcher.getYRot(); pitch=watcher.getXRot();
                flying=watcher.getAbilities().flying; watcher.getAbilities().flying=true;watcher.onUpdateAbilities();
                if(FIXED)watcher.connection.teleport(SHOULDER.x,SHOULDER.y,SHOULDER.z,SIDE_YAW,SIDE_PITCH);
                else watcher.connection.teleport(SITE.x-13,SITE.y+6,SITE.z+19,130,18);
                return;
            }
            if(!ready){
                if(++warm<110 || !l.hasChunkAt(BlockPos.containing(SITE)))return;
                for(int[] spec:FIXTURES){
                    var at=new BlockPos(spec[0],spec[1],spec[2]);
                    if(!l.hasChunkAt(at)){
                        if(warm>1100)throw new IllegalStateException("Rest fixture chunk did not load "+at);
                        return;
                    }
                }
                var seat=BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:brown_seat")).orElseThrow();
                if(FIXED){
                    var p=BlockPos.containing(SHOULDER);
                    if(!l.hasChunkAt(p)||!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)||
                       !l.getBlockState(p).getCollisionShape(l,p).isEmpty()||
                       !l.getBlockState(p.above()).getCollisionShape(l,p.above()).isEmpty())
                        throw new IllegalStateException("Fixed camera shoulder is blocked "+p);
                    out("fixed-camera.tsv",SHOULDER+"\t"+SIDE_YAW+"\t"+SIDE_PITCH);
                }
                // Verify the entire fixture list before writing any blocks.
                for(int[] spec:FIXTURES){
                    var p=new BlockPos(spec[0],spec[1],spec[2]);var block=spec[3]==0?seat:Blocks.CAMPFIRE;
                    if(!l.hasChunkAt(p)||(!l.getBlockState(p).isAir()&&!l.getBlockState(p).is(block))||
                       !l.getBlockState(p.above()).isAir()||!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)||
                       !l.getFluidState(p).isEmpty())throw new IllegalStateException("Rest fixture intersects terrain "+p+" at="+l.getBlockState(p)+" above="+l.getBlockState(p.above())+" below="+l.getBlockState(p.below()));
                }
                for(int[] spec:FIXTURES){
                    var p=new BlockPos(spec[0],spec[1],spec[2]);var block=spec[3]==0?seat:Blocks.CAMPFIRE;
                    if(l.getBlockState(p).isAir()){
                        var state=block.defaultBlockState();
                        if(block==Blocks.CAMPFIRE)state=state.setValue(net.minecraft.world.level.block.CampfireBlock.LIT,false);
                        l.setBlockAndUpdate(p,state);
                    }
                }
                ready=true;return;
            }
            if(!rolling){
                if(!Files.exists(OUT.resolve("recording")))return;
                if(!l.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT))throw new IllegalStateException("Daylight cycle disabled; will not fake full day");
                oldDay=l.getDayTime();oldGame=l.getGameTime();
                base=Math.floorDiv(oldDay,DAY)*DAY;l.setDayTime(base);
                started=l.getGameTime();rolling=true;
                out("timeline.tsv","game_tick\tday_tick\tvisitors\tmode\trole\tvehicle\tposition");
            }
            long elapsed=l.getGameTime()-started;
            var cart=l.getEntity(WAGON);
            if(Boolean.getBoolean("godone.roadDayWagon")&&elapsed>=60&&elapsed<=600&&!wagonBoarded&&cart!=null&&cart.getTags().contains("intercity_native_wagon")&&!cart.isVehicle()
                &&l.getEntity(DRIVER) instanceof net.minecraft.world.entity.Mob driver && driver.isAlive() && driver.getVehicle()==null
                &&driver.distanceToSqr(cart)<20 && cart.getPassengers().isEmpty()){
                if(driver.startRiding(cart,true)&&cart.getControllingPassenger()==driver){
                    wagonBoarded=true;wagonStart=cart.position();
                    out("wagon.tsv",elapsed+"\tboarded\t"+wagonStart);
                }
            }
            if(wagonBoarded&&cart!=null&&elapsed%100==0&&elapsed<3000){
                out("wagon.tsv",elapsed+"\t"+cart.position().distanceTo(wagonStart)+"\t"+cart.position()+"\t"+
                    (cart.getControllingPassenger()!=null&&DRIVER.equals(cart.getControllingPassenger().getUUID())));
            }
            if(elapsed%100==0){
                var local=l.getEntities((Entity)null,new AABB(SITE,SITE).inflate(75,15,75),
                    a->id(a).equals("realwalkers:walker")||id(a).equals("trotting_wagons:conestoga_wagon"));
                var lines=new StringBuilder();
                for(var a:local){
                    var data=a.getPersistentData();
                    var type=a.getVehicle()==null?"":id(a.getVehicle());
                    var mode=data.getString("GodoneIntercityMode");
                    var role=data.getString("GodoneIssuedUniform");
                    observed.add(mode+":"+type);
                    lines.append(elapsed).append('\t').append(l.getDayTime()-base).append('\t').append(a.getStringUUID()).append('\t')
                        .append(mode).append('\t').append(role).append('\t').append(type).append('\t').append(a.blockPosition().toShortString()).append('\n');
                }
                if(!lines.isEmpty())Files.writeString(OUT.resolve("timeline.tsv"),lines,StandardOpenOption.APPEND);
                if(elapsed%1200==0)out("progress.tsv",elapsed+"\t"+(l.getDayTime()-base)+"\t"+local.size()+"\t"+s.getCurrentSmoothedTickTime());
            }
            if(elapsed>=DAY){
                long dayTicks=l.getDayTime()-base;
                out("result.txt","game_ticks="+elapsed+" day_ticks="+dayTicks+" observed="+observed);
                out("record-stop","Full unaccelerated day sampled; recording is ending.");ending=true;
            }
        }catch(Exception ex){
            LogUtils.getLogger().error("GODONE_ROAD_DAY observation failed",ex);
            restore(l);
            try{out("failure.txt",ex.toString());out("record-stop","Incomplete run.");}catch(Exception ignored){}
            ending=true;
        }
    }
    private static void restore(ServerLevel l){
        if(rolling)l.setDayTime(oldDay+l.getGameTime()-oldGame);
        rolling=false;
        if(watcher!=null&&home!=null&&watcher.isAlive()&&watcher.serverLevel()==l){
            watcher.getAbilities().flying=flying;watcher.onUpdateAbilities();
            watcher.connection.teleport(home.x,home.y,home.z,yaw,pitch);home=null;
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){if(ON)restore(e.getServer().overworld());}

    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client {
        private static ArmorStand eye;
        private static Vec3 focus=SITE,from=SITE.add(13,5,9);
        private static int n,endWait;
        private static boolean gui;
        private static net.minecraft.client.CameraType originalView;
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(!ON)return;
            var mc=Minecraft.getInstance();
            if(ending){
                if(Files.exists(OUT.resolve("capture-done"))||++endWait>500){
                    if(eye!=null||originalView!=null){mc.setCameraEntity(mc.player);mc.options.hideGui=gui;}
                    if(originalView!=null)mc.options.setCameraType(originalView);
                    mc.stop();
                }
                return;
            }
            if(!ready||mc.level==null||mc.player==null||mc.screen!=null)return;
            if(FIXED){
                if(n==0){
                    originalView=mc.options.getCameraType();
                    gui=mc.options.hideGui;
                    mc.options.hideGui=true;
                    mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    // The observer's own first-person view suppresses rendering their own face.
                    mc.setCameraEntity(mc.player);
                }
                mc.player.setYRot(SIDE_YAW);mc.player.setXRot(SIDE_PITCH);
                mc.player.yRotO=SIDE_YAW;mc.player.xRotO=SIDE_PITCH;
                if(++n==60)try{out("ready","Stationary player's first-person side view ready.");}
                    catch(Exception ex){LogUtils.getLogger().warn("Capture signal failed",ex);}
                return;
            }
            if(eye==null){
                gui=mc.options.hideGui;mc.options.hideGui=true;
                eye=new ArmorStand(mc.level,from.x,from.y,from.z);
                mc.setCameraEntity(eye);
            }
            if(++n%12==0){
                var actors=mc.level.getEntities((Entity)null,new AABB(SITE,SITE).inflate(75,13,75),a->
                    id(a).equals("realwalkers:walker")||id(a).equals("realwalkers:handcart")||id(a).equals("trotting_wagons:conestoga_wagon"));
                Entity interesting=null;double best=-1e5;
                for(var a:actors){
                    double weight=a.isPassenger()||a.isVehicle()?7:0;
                    if(id(a).equals("realwalkers:walker")&&a.walkDist!=a.walkDistO)weight+=20;
                    if(a.getVehicle()!=null&&id(a.getVehicle()).contains("seat")) weight+=10;
                    if(id(a).contains("wagon")&&a.isVehicle()&&a.getDeltaMovement().horizontalDistanceSqr()>.0001)weight+=38;
                    double score=weight-0.16*a.position().distanceTo(SITE)-0.28*a.position().distanceTo(focus);
                    if(score>best){best=score;interesting=a;}
                }
                if(interesting!=null)focus=focus.lerp(interesting.position().add(0,.85,0),.22);
                else focus=focus.lerp(SITE,.04);
            }
            var intended=focus.add(7.3,2.4,7.1);
            // Pick a clear camera approach without editing leaves or hiding parts of the world.
            var cam=from.lerp(intended,.047);
            var ray=mc.level.clip(new net.minecraft.world.level.ClipContext(focus,cam,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,eye));
            if(ray.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)
                cam=ray.getLocation().add(ray.getLocation().vectorTo(focus).normalize().scale(.38));
            var aim=focus.subtract(cam.add(0,eye.getEyeHeight(),0));
            float newYaw=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z));
            float newPitch=(float)-Math.toDegrees(Math.atan2(aim.y,Math.sqrt(aim.horizontalDistanceSqr())));
            eye.xo=from.x;eye.yo=from.y;eye.zo=from.z;eye.yRotO=eye.getYRot();eye.xRotO=eye.getXRot();
            eye.setPos(cam);eye.setYRot(eye.getYRot()+Mth.wrapDegrees(newYaw-eye.getYRot())*.14f);eye.setXRot(Mth.lerp(.12f,eye.getXRot(),newPitch));
            from=cam;
            if(n==45)try{out("ready","Game view ready; capture at native rate with Complementary.");}catch(Exception ex){LogUtils.getLogger().warn("Capture signal failed",ex);}
        }
    }
}
