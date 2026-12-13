package dev.aeroprobe;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.BufferedWriter;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Time native inputs on a separately verified road. No position or velocity writes. */
@EventBusSubscriber(modid="aeroprobe")
public final class IntercityNativeTiming {
    private record Point(double chain,double x,double z){}
    private static final String TEST=System.getProperty("realwalkers.intercityTiming","");
    private static final boolean CART=TEST.equals("wagon"), ON=CART||TEST.equals("walk");
    private static final Path ROAD=Path.of("evidence/intercity-travel-approved.json"),
        RUN=Path.of(".intercity-timing-"+TEST), LOG=Path.of("evidence/intercity-timing-"+TEST+".tsv"),
        RESULT=Path.of("evidence/intercity-timing-"+TEST+"-result.txt");
    private static volatile List<Point> route;
    private static volatile boolean ready,begun,finished;
    private static volatile int current;
    private static long firstNano,firstTick,vehicleId=-1;
    private static Vec3 last,checkpoint;
    private static int still,frames;
    private static double total,checkedDistance;
    private static long checkedTick;
    private static BufferedWriter audit;
    private static boolean validVehicle(Entity who,net.minecraft.world.entity.player.Player p){
        return who!=null&&BuiltInRegistries.ENTITY_TYPE.getKey(who.getType()).getNamespace().equals("trotting_wagons")&&who.getControllingPassenger()==p;
    }
    private static Vec3 position(net.minecraft.world.entity.player.Player p){return CART&&p.getVehicle()!=null?p.getVehicle().position():p.position();}
    private static double dist(Vec3 p,Point q){return Math.hypot(p.x-q.x,p.z-q.z);}
    private static double moved(Vec3 a,Vec3 b){return Math.hypot(a.x-b.x,a.z-b.z);}
    private static List<Point> approved()throws Exception{
        if(Files.size(ROAD)>1_500_000)throw new IllegalArgumentException("approved route manifest too large");
        var j=JsonParser.parseString(Files.readString(ROAD)).getAsJsonObject();
        if(!j.get("pavement_continuity_verified").getAsBoolean())throw new IllegalArgumentException("road must be repaired and physically verified first");
        var out=new ArrayList<Point>();double prev=-1;
        for(var v:j.getAsJsonArray("route")){
            var a=v.getAsJsonArray(); double chain=a.get(0).getAsDouble(),x=a.get(1).getAsDouble()+.5,z=a.get(2).getAsDouble()+.5;
            if(chain<=prev||x<-8693||x>-4070||z<12140||z>12900)throw new IllegalArgumentException("route bounds");
            prev=chain;out.add(new Point(chain,x,z));
        }
        if(out.size()<450||out.size()>18000||prev<4700||prev>6100)throw new IllegalArgumentException("unexpected road extent");
        return List.copyOf(out);
    }
    @SubscribeEvent public static void server(ServerTickEvent.Post event){
        if(!ON||finished||!Files.isRegularFile(ROAD))return;
        var s=event.getServer();var level=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||level.getSeed()!=162601||
                !"Qicheng".equals(s.getWorldData().getLevelName()))return;
        var p=s.getPlayerList().getPlayers().getFirst();
        try{
            if(route==null)route=approved();
            if(p.serverLevel()!=level||p.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL||
              !p.isAlive()||p.getAbilities().flying||(!CART&&p.isPassenger())||(CART&&!validVehicle(p.getVehicle(),p))){
                if(begun)end("invalid rider or survival state",s.getTickCount());
                return;
            }
            var v=position(p);
            if(!begun){
                if(dist(v,route.getFirst())>1.25)return;
                ready=true;
                if(!Files.isRegularFile(RUN))return;
                audit=Files.newBufferedWriter(LOG,StandardOpenOption.CREATE_NEW);
                audit.write("tick\tseconds\tx\ty\tz\tchainage\tgameTime\n");
                last=checkpoint=v;firstTick=checkedTick=s.getTickCount();firstNano=System.nanoTime();
                if(CART)vehicleId=p.getVehicle().getId();
                begun=true;
                return;
            }
            if(CART&&p.getVehicle().getId()!=vehicleId){end("wagon changed",s.getTickCount());return;}
            double step=moved(v,last);
            // A lagged integrated client can deliver several legitimate input
            // packets in one server tick. Allow bounded catch-up, while still
            // rejecting discontinuities and unrealistically fast intervals.
            if(step>(CART?6.0:4.0)){
                LogUtils.getLogger().warn("Intercity movement discontinuity {} -> {} ({} blocks)",last,v,step);
                end("unexpected position discontinuity",s.getTickCount());return;
            }
            last=v;total+=step;
            if(s.getTickCount()-checkedTick>=40){
                if(!CART&&(total-checkedDistance)>20.0){end("walking movement interval implausibly fast",s.getTickCount());return;}
                checkedTick=s.getTickCount();checkedDistance=total;
            }
            int i=current;
            double near=dist(v,route.get(i));int best=i;
            for(int k=i+1;k<Math.min(route.size(),i+20);k++){
                double d=dist(v,route.get(k));if(d<near){near=d;best=k;}
            }
            if(near>5.25){end("left the road",s.getTickCount());return;}
            current=best;
            if(moved(v,checkpoint)>1.0){still=0;checkpoint=v;}else if(++still>320){end("obstruction or wagon did not move",s.getTickCount());return;}
            int t=s.getTickCount();
            if(t%20==0){
                audit.write(t+"\t"+((System.nanoTime()-firstNano)/1e9)+"\t"+v.x+"\t"+v.y+"\t"+v.z+"\t"+route.get(best).chain+"\t"+level.getGameTime()+"\n");
                audit.flush();
            }
            if(best>=route.size()-2&&dist(v,route.getLast())<1.25&&total>4700)end("VERIFIED",t);
        }catch(Exception ex){finished=true;try{if(audit!=null)audit.close();}catch(Exception ignored){}LogUtils.getLogger().error("Intercity timing did not complete",ex);}
    }
    private static void end(String why,int tick)throws Exception{
        finished=true;audit.close();
        Files.writeString(RESULT,why+" mode="+TEST+" seconds="+((System.nanoTime()-firstNano)/1e9)+
                " ticks="+(tick-firstTick)+" physicalDistance="+total+" chainage="+route.get(current).chain+
                " wagonEntity="+vehicleId+"\n",StandardOpenOption.CREATE_NEW);
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Controls {
        @SubscribeEvent public static void tick(ClientTickEvent.Pre event){
            if(!ON)return;
            var m=Minecraft.getInstance();var p=m.player;
            if(finished){m.options.keyUp.setDown(false);m.options.keyLeft.setDown(false);m.options.keyRight.setDown(false);return;}
            if(!ready||p==null||m.screen!=null||m.levelRenderer.countRenderedSections()<18)return;
            if(!begun){
                if(++frames==60)try{
                    Files.writeString(Path.of(".intercity-timing-"+TEST+"-ready"),"start line and native view ready\n",StandardOpenOption.CREATE_NEW);
                }catch(Exception ignored){}
                return;
            }
            var v=position(p);
            int k=Math.min(route.size()-1,current+1);
            double desired=route.get(current).chain+(CART?5.0:2.1);
            while(k<route.size()-1&&route.get(k).chain<desired)k++;
            var q=route.get(k);
            float target=(float)Math.toDegrees(Math.atan2(v.x-q.x,q.z-v.z));
            if(CART){
                if(!validVehicle(p.getVehicle(),p))return;
                float delta=Mth.wrapDegrees(target-p.getVehicle().getYRot());
                m.options.keyLeft.setDown(delta< -1.5f);
                m.options.keyRight.setDown(delta>1.5f);
            }else{
                p.setYRot(target);
                m.options.keySprint.setDown(false);
                m.options.keyUp.setDown(true);
            }
        }
    }
}
