package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observe natural admissions and native movement, never position or steer any subject. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfTradeTrafficCloseProbe {
    static final boolean ON=Boolean.getBoolean("godone.intercityTrafficCloseProbe");
    static final Path OUT=Path.of("evidence/godone-intercity-traffic-669");
    static final Map<UUID,Vec3> first=new HashMap<>();
    static final Map<UUID,Double> moved=new HashMap<>();
    static final Map<UUID,String> roles=new HashMap<>();
    static ServerPlayer cam;static Vec3 home;static GameType mode;static float yaw,pitch;
    static long armed,recorded,cameraSet;
    static boolean done;
    static volatile boolean close;
    private DwarfTradeTrafficCloseProbe(){}
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
        var s=ev.getServer();var w=s.overworld();long tick=s.getTickCount();
        if(!ON||done||tick<140||s.getPlayerCount()!=1||w.getSeed()!=162601L||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try {
            if(cam==null){
                Files.createDirectories(OUT);
                cam=s.getPlayerList().getPlayers().getFirst();home=cam.position();mode=cam.gameMode.getGameModeForPlayer();yaw=cam.getYRot();pitch=cam.getXRot();
                cam.setGameMode(GameType.CREATIVE);
                cam.connection.teleport(-4271.5,110.5,12561.5,0,1);
                armed=tick;return;
            }
            var box=new net.minecraft.world.phys.AABB(-4410,93,12465,-4160,128,12614);
            if(tick%10==0)for(var n:w.getEntities(cam,box,x->x.getPersistentData().getString("GodoneIntercityTrip").startsWith("qa-"))){
                Vec3 was=first.putIfAbsent(n.getUUID(),n.position());
                if(was==null)was=n.position();
                String id=n.getPersistentData().getString("GodoneIntercityTrip");
                roles.put(n.getUUID(),id);moved.merge(n.getUUID(),was.distanceTo(n.position()),Math::max);
                if("qa-hauler".equals(id)&&n.getPersistentData().hasUUID("GodoneHandcart")){
                    Entity c=w.getEntity(n.getPersistentData().getUUID("GodoneHandcart"));
                    if(c!=null){
                        Vec3 origin=first.putIfAbsent(c.getUUID(),c.position());
                        if(origin==null)origin=c.position();
                        roles.put(c.getUUID(),"coupled-cart");
                        moved.merge(c.getUUID(),origin.distanceTo(c.position()),Math::max);
                    }
                }
            }
            if(cameraSet==0&&(roles.size()>=5||tick-armed>550)){
                int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,-4271,12561);
                cam.connection.teleport(-4271.5,Math.max(109.2,ground+2.2),12561.5,180,5);
                cameraSet=tick;return;
            }
            if(recorded==0&&cameraSet>0&&tick-cameraSet>=55){
                Files.writeString(OUT.resolve("ready"),"native registered route traffic, close shot after camera settles");
                recorded=tick;return;
            }
            if(recorded==0)return;
            boolean friends=roles.entrySet().stream().filter(e->e.getValue().equals("qa-friends")&&moved.getOrDefault(e.getKey(),0.)>=10).count()>=2;
            boolean solo=roles.entrySet().stream().anyMatch(e->e.getValue().equals("qa-solitary")&&moved.getOrDefault(e.getKey(),0.)>=10);
            boolean tow=roles.entrySet().stream().anyMatch(e->e.getValue().equals("qa-hauler")&&moved.getOrDefault(e.getKey(),0.)>=8)
                &&roles.entrySet().stream().anyMatch(e->e.getValue().equals("coupled-cart")&&moved.getOrDefault(e.getKey(),0.)>=7);
            if(tick-recorded>650||(friends&&solo&&tow&&tick-recorded>360)){
                if(!Files.isRegularFile(OUT.resolve("shot-done"))){
                    var q=new StringBuilder("native party="+friends+" solo="+solo+" tow="+tow+" mspt="+s.getCurrentSmoothedTickTime()+"\n");
                    for(var e:roles.entrySet())q.append(e.getValue()).append(' ').append(e.getKey()).append(" moved=").append(moved.getOrDefault(e.getKey(),0.)).append('\n');
                    Files.writeString(OUT.resolve("result.txt"),q.toString());Files.writeString(OUT.resolve("shot-done"),"bounded native travel observation");
                    LogUtils.getLogger().info("GODONE_INTERCITY_PROBE {}",q.toString().replace('\n',' '));
                }else if(Files.isRegularFile(OUT.resolve("capture-done"))||tick-recorded>850){
                    restore();s.saveEverything(true,true,true);done=true;close=true;
                }
            }
        }catch(Exception e){LogUtils.getLogger().error("GODONE_INTERCITY_PROBE failed",e);restore();done=true;close=true;}
    }
    private static void restore(){
        if(cam!=null&&cam.isAlive()){cam.setGameMode(mode);cam.connection.teleport(home.x,home.y,home.z,yaw,pitch);}
        cam=null;
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client{
        static boolean hidden,old;
        @SubscribeEvent public static void tick(ClientTickEvent.Post t){
            if(!ON)return;
            var mc=Minecraft.getInstance();
            if(!hidden&&Files.isRegularFile(OUT.resolve("ready"))){old=mc.options.hideGui;mc.options.hideGui=true;hidden=true;}
            if(close){if(hidden)mc.options.hideGui=old;mc.stop();}
        }
    }
}
