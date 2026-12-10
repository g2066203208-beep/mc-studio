package dev.realwalkers.aquaticorchestra.piano;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="aquaticorchestra")
public final class PianoSession {
    private static final Map<UUID,State> ACTIVE=new HashMap<>();
    private static int nonce;
    private static final class State {
        final ItemStack stack; final int id,kind; final boolean free; final long time; final int yaw; final Object level;
        final PianoChart.Nets nets=new PianoChart.Nets();
        int next,hit,total,buttons;
        double aim=64;
        long last=Long.MIN_VALUE,lastKey=Long.MIN_VALUE;
        State(ServerPlayer p,ItemStack item,int kind){
            stack=item;id=++nonce;this.kind=kind;time=p.level().getGameTime();level=p.level();
            yaw=(int)(Mth.wrapDegrees(p.getYRot())*100);free=p.isShiftKeyDown();
        }
    }
    public static int kind(ItemStack item) {
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        if(!id.getNamespace().equals("aquaticorchestra"))return -1;
        return switch(id.getPath()){case "grand"->0;case "piano"->1;default->-1;};
    }
    public static void start(ServerPlayer p,ItemStack item,int kind){
        if(ACTIVE.containsKey(p.getUUID()))return; // A held use key cannot restart a chart.
        var s=new State(p,item,kind);ACTIVE.put(p.getUUID(),s);
        PacketDistributor.sendToPlayer(p,new PianoPackets.Stage(s.id,s.kind+(s.free?2:0),s.time,s.yaw));
        System.out.println("AQUA_PIANO start "+s.kind+" session="+s.id+" keys=88 free="+s.free);
    }
    private static void stop(ServerPlayer p,boolean notice){
        var s=ACTIVE.remove(p.getUUID());
        if(s!=null){
            PacketDistributor.sendToPlayer(p,new PianoPackets.Stage(s.id,-1,0,0));
            if(notice)p.displayClientMessage(net.minecraft.network.chat.Component.literal("🎵 "+s.hit+" / "+s.total),true);
            System.out.println("AQUA_PIANO stop "+s.kind+" hit="+s.hit+" total="+s.total);
        }
    }
    public static void input(ServerPlayer p,PianoPackets.Aim x){
        var s=ACTIVE.get(p.getUUID());
        if(s==null||x.nonce()!=s.id||x.target()<2100||x.target()>10800||x.buttons()<0||x.buttons()>4)return;
        if(x.buttons()==4){stop(p,!s.free);return;}
        if(s.free)return;
        long now=p.level().getGameTime();
        if(s.last==now)return;
        s.last=now;
        s.aim=x.target()/100.0;s.buttons=x.buttons();
    }
    public static void direct(ServerPlayer p,PianoPackets.Key in){
        var s=ACTIVE.get(p.getUUID());
        if(s==null||in.nonce()!=s.id||s.level!=p.level()||!p.isAlive()||p.isSpectator()||
           (p.getMainHandItem()!=s.stack&&p.getOffhandItem()!=s.stack)||
           in.note()<PianoChart.MIN||in.note()>PianoChart.MAX||
           in.lookYaw()<-18000||in.lookYaw()>18000||
           in.lookPitch()<-9000||in.lookPitch()>9000)return;
        long tick=p.level().getGameTime();
        if(s.lastKey==tick)return;
        float yaw=in.lookYaw()/100f,pitch=in.lookPitch()/100f;
        if(Math.abs(Mth.wrapDegrees(p.getYRot()-yaw))>15||Math.abs(p.getXRot()-pitch)>15)return;
        int note=PianoKeys.pick(p,s.yaw/100f,yaw,pitch);
        if(note!=in.note())return;
        s.lastKey=tick;
        strike(p,s,note);
        if(Boolean.getBoolean("aquaticorchestra.pianoTrace"))
            System.out.println("AQUA_PIANO direct kind="+s.kind+" note="+note);
    }
    private static void strike(ServerPlayer p,State s,int m){
        int root=Math.max(s.kind==0?24:30,Math.min(s.kind==0?108:96,24+6*Math.round((m-24)/6f)));
        float pitch=(float)Math.pow(2,(m-root)/12.0);
        var sound=Holder.direct(SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("aquaticorchestra","pianokey."+(s.kind==0?"grand":"electric")+"."+root)));
        p.level().playSound(null,p.getX(),p.getY()+1,p.getZ(),sound,SoundSource.PLAYERS,.57f,pitch);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){ ACTIVE.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        var s=ACTIVE.get(p.getUUID());if(s==null)return;
        if(s.level!=p.level()||!p.isAlive()||p.isSpectator()||
           (p.getMainHandItem()!=s.stack&&p.getOffhandItem()!=s.stack)){stop(p,false);return;}
        if(s.free)return;
        long now=p.level().getGameTime();long age=now-s.time;
        if(s.last!=Long.MIN_VALUE&&now-s.last>8)s.buttons=0;
        s.nets.step(s.aim,(s.buttons&1)!=0,(s.buttons&2)!=0);
        while(s.next<PianoChart.SCORE.size()&&PianoChart.SCORE.get(s.next).tick()<=age){
           var cue=PianoChart.SCORE.get(s.next++);
           int accepted=0;
           for(int m:cue.notes()){
               s.total++;
               if(!s.nets.catchNote(m))continue;
               accepted++;s.hit++;
               strike(p,s,m);
           }
           System.out.println("AQUA_PIANO cue tick="+cue.tick()+" hits="+accepted+" notes="+cue.notes().length+
                              " left="+s.nets.left+" right="+s.nets.right);
        }
        if(age>=PianoChart.END)stop(p,true);
    }
    private PianoSession(){}
}
