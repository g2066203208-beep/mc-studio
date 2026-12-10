package dev.realwalkers.aquaticorchestra.guitar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="aquaticorchestra")
public final class GuitarSession {
    private static final Map<UUID,State> ACTIVE=new HashMap<>();
    private static int nonce;
    private static final class State {
        final ItemStack stack;
        final int id,kind;
        final long start;
        final Object level;
        final long[] lastLane=new long[6];
        int next,hit,graded;
        long last=Long.MIN_VALUE;
        State(ServerPlayer p,ItemStack stack,int kind) {
            this.stack=stack;this.kind=kind;id=++nonce;start=p.level().getGameTime();level=p.level();
            java.util.Arrays.fill(lastLane,Long.MIN_VALUE);
        }
    }
    public static int kind(ItemStack item) {
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        if(!id.getNamespace().equals("aquaticorchestra"))return -1;
        return switch(id.getPath()){case "electric"->0;case "guitar"->1;case "bass"->2;default->-1;};
    }
    public static void start(ServerPlayer p,ItemStack stack,int kind){
        if(p.isShiftKeyDown()){stop(p,true);return;}
        if(ACTIVE.containsKey(p.getUUID()))return;
        var s=new State(p,stack,kind);ACTIVE.put(p.getUUID(),s);
        PacketDistributor.sendToPlayer(p,new GuitarPackets.Stage(s.id,s.kind,s.start,Math.round(p.getYRot()*100)));
        System.out.println("AQUA_GUITAR start "+s.kind+" session="+s.id+" lanes=5");
    }
    private static void stop(ServerPlayer p,boolean notice){
        var s=ACTIVE.remove(p.getUUID());
        if(s==null)return;
        PacketDistributor.sendToPlayer(p,new GuitarPackets.Stage(s.id,-1,0,0));
        if(notice)p.displayClientMessage(Component.literal("♪ "+s.hit+" / "+s.graded),true);
        System.out.println("AQUA_GUITAR stop "+s.kind+" hits="+s.hit+" / "+s.graded);
    }
    public static void input(ServerPlayer p,GuitarPackets.Aim x){
        var s=ACTIVE.get(p.getUUID());
        if(s==null||x.nonce()!=s.id||x.lane()<-1||x.lane()>5)return;
        if(x.lane()==-1){stop(p,true);return;}
        long now=p.level().getGameTime();
        if(s.last==now)return;
        s.last=now;
        if(x.lane()>0)s.lastLane[x.lane()]=now-s.start;
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){ACTIVE.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        var s=ACTIVE.get(p.getUUID());if(s==null)return;
        if(s.level!=p.level()||!p.isAlive()||p.isSpectator()||
            (p.getMainHandItem()!=s.stack&&p.getOffhandItem()!=s.stack)){stop(p,false);return;}
        long age=p.level().getGameTime()-s.start;
        var score=GuitarChart.score(s.kind);
        while(s.next<score.size()&&score.get(s.next).tick()<=age){
            var cue=score.get(s.next++);
            // Always play the actual score, even on a missed cursor prompt.
            // Chord voicing is supplied by the chart, never the gameplay lane.
            for(var n:cue.notes()){
                int shortFlag=cue.shortNote()?1:0;
                var id=ResourceLocation.fromNamespaceAndPath("aquaticorchestra","guitarnote."+s.kind+"."+n.midi()+"."+shortFlag);
                p.level().playSound(null,p.getX(),p.getY()+1,p.getZ(),Holder.direct(SoundEvent.createVariableRangeEvent(id)),
                    SoundSource.PLAYERS,(float)(.55/Math.pow(cue.notes().length,.55)),1f);
            }
            System.out.println("AQUA_GUITAR cue tick="+cue.tick()+" lane="+cue.lane()+" notes="+cue.notes().length);
        }
        while(s.graded<score.size()&&score.get(s.graded).tick()+2<=age){
            var cue=score.get(s.graded++);
            long cursor=s.lastLane[cue.lane()];
            if(cursor>=cue.tick()-2&&cursor<=cue.tick()+2)s.hit++;
        }
        if(age>=GuitarChart.END)stop(p,true);
    }
    private GuitarSession(){}
}
