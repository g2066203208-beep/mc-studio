package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observes persistent road NPCs in the original save; never creates, reassigns or stages their skins. */
@EventBusSubscriber(modid="aeroprobe")
public final class GodoneRoadSkinWitness {
    private static final boolean ON=Boolean.getBoolean("godone.skinMotionWitness");
    private static final Path OUT=Path.of(System.getProperty("godone.dwarfFilm","evidence/godone-road-skins-678"));
    private static final Map<UUID,String> seen=new LinkedHashMap<>();
    private static ServerPlayer observer;private static Vec3 origin;private static GameType mode;
    private static float yaw,pitch;private static long day,clock,armed,recorded;
    private static volatile boolean ready,finished;
    private static boolean shot;
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
        var s=ev.getServer();var w=s.overworld();long t=s.getTickCount();
        if(!ON||finished||t<140||s.getPlayerCount()!=1||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(observer==null){
                Files.createDirectories(OUT);observer=s.getPlayerList().getPlayers().getFirst();
                origin=observer.position();mode=observer.gameMode.getGameModeForPlayer();yaw=observer.getYRot();pitch=observer.getXRot();
                day=w.getDayTime();clock=w.getGameTime();w.setDayTime(4200);observer.setGameMode(GameType.CREATIVE);
                observer.getAbilities().flying=true;observer.onUpdateAbilities();
                observer.connection.teleport(-4271.5,111.5,12553.5,180,5);armed=t;return;
            }
            if(shot){
                if(Files.isRegularFile(OUT.resolve("capture-done"))||t-recorded>510){restore();s.saveEverything(true,true,true);finished=true;}
                return;
            }
            if(t%6==0){
                var all=w.getEntitiesOfClass(Mob.class,new AABB(-4350,90,12490,-4170,134,12600),
                        a->a.isAlive()&&!key(a).isEmpty()&&a.getPersistentData().getString("GodoneIntercityTrip").startsWith("qa-"));
                for(var a:all)seen.put(a.getUUID(),key(a));
                if(!all.isEmpty() && (ready||t-armed>100)){
                    var subject=all.getFirst(); // stable registry order prevents switching camera every sample
                    if(recorded>0&&t-recorded>=145&&all.size()>1)subject=all.get(1);
                    var next=subject.position();
                    var view=subject.getViewVector(1);
                    if(view.horizontalDistance()<.2)view=new Vec3(0,0,-1);
                    var n=view.multiply(1,0,1).normalize();var pos=next.add(n.scale(3.1)).add(0,.85,0);
                    int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(int)Math.floor(pos.x),(int)Math.floor(pos.z));
                    if(pos.y>=ground-.1&&w.getBlockState(net.minecraft.core.BlockPos.containing(pos)).getCollisionShape(w,net.minecraft.core.BlockPos.containing(pos)).isEmpty()){
                        double dx=pos.x-next.x,dz=pos.z-next.z;
                        var ang=(float)Math.toDegrees(Math.atan2(dx,-dz));
                        observer.connection.teleport(pos.x,pos.y,pos.z,ang,8);
                        if(seen.size()>=2&&t-armed>=175)ready=true;
                    }
                }
            }
            if(ready&&recorded==0&&Files.isRegularFile(OUT.resolve("recording")))recorded=t;
            if(recorded>0&&t-recorded>=390||t-armed>=890){
                var keys=new HashSet<String>(seen.values());
                Files.writeString(OUT.resolve("result.txt"),"existing road NPCs="+seen.size()+" unique persistent skin keys="+keys.size()+"\n"+seen);
                Files.writeString(OUT.resolve("shot-done"),"original road skins observation");shot=true;if(recorded==0)recorded=t;
            }
        }catch(Exception ex){LogUtils.getLogger().error("Godone original road skin proof failed",ex);restore();finished=true;}
    }
    private static java.lang.reflect.Method keyMethod;
    private static String key(Mob m){
        if(!m.getClass().getName().equals("dev.realwalkers.Walker"))return "";
        try{
            if(keyMethod==null)keyMethod=m.getClass().getMethod("assignedSkinKey");
            return (String)keyMethod.invoke(m);
        }catch(ReflectiveOperationException ex){return "";}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){if(ON)restore();}
    private static void restore(){
        if(observer!=null){
            var w=observer.serverLevel();w.setDayTime(day+Math.max(0,w.getGameTime()-clock));
            observer.setGameMode(mode);observer.connection.teleport(origin.x,origin.y,origin.z,yaw,pitch);observer=null;
        }
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client{
        static int settled;static boolean hidden,previous;
        @SubscribeEvent public static void tick(ClientTickEvent.Post ev){
            if(!ON)return;var m=Minecraft.getInstance();
            if(finished){if(hidden)m.options.hideGui=previous;m.stop();return;}
            if(!ready||hidden||m.player==null||m.screen!=null||m.levelRenderer.countRenderedSections()<12)return;
            if(++settled==28)try{
                previous=m.options.hideGui;m.options.hideGui=true;hidden=true;
                Files.writeString(OUT.resolve("ready"),"original NPC skin observer ready");
            }catch(Exception ignored){}
        }
    }
}
