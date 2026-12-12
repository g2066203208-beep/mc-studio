package dev.realwalkers.arcane;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.joml.Vector3f;
import org.slf4j.Logger;

/** Isolated grade-IV bare-hand casting lab; NOT an enrollment/advancement implementation. */
public final class ArcaneCasting {
    private static final Logger LOG=LogUtils.getLogger();
    private static final Map<ServerPlayer,State> states=new WeakHashMap<>();
    private static final boolean QA=Boolean.getBoolean("onegod.arcane.qa");
    public static volatile Status clientStatus=new Status(false,0,0);
    private static final class State {
        int mana=ArcaneRules.MAX_MANA, cooldown, pending;
        ArcaneRules.Spell spell;
    }
    public record Cast(int element,int rune) implements CustomPacketPayload {
        public static final Type<Cast> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","arcane_cast"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Cast> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.element);b.writeVarInt(p.rune);},b->new Cast(b.readVarInt(),b.readVarInt()));
        public Type<Cast> type(){return TYPE;}
    }
    public record Status(boolean enabled,int mana,int cooldown) implements CustomPacketPayload {
        public static final Type<Status> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","arcane_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Status> CODEC=StreamCodec.of((b,p)->{b.writeBoolean(p.enabled);b.writeVarInt(p.mana);b.writeVarInt(p.cooldown);},b->new Status(b.readBoolean(),b.readVarInt(),b.readVarInt()));
        public Type<Status> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent e){
        var reg=e.registrar("arcane1").optional();
        reg.playToServer(Cast.TYPE,Cast.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)begin(sp,p);}));
        reg.playToClient(Status.TYPE,Status.CODEC,(p,c)->c.enqueueWork(()->clientStatus=p));
    }
    // Explicit creative QA opt-in; no changes to current faction, player rank or production saves.
    private static boolean enabled(ServerPlayer p){return QA && p.isCreative() && !p.isSpectator();}
    private static void sync(ServerPlayer p,State s){
        if(NetworkRegistry.hasChannel(p.connection,Status.TYPE.id()))PacketDistributor.sendToPlayer(p,new Status(enabled(p),s.mana,s.cooldown));
    }
    private static void begin(ServerPlayer p,Cast req){
        if(!enabled(p)||!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty()||!ArcaneRules.valid(req.element,req.rune))return;
        State s=states.computeIfAbsent(p,k->new State());
        var spell=ArcaneRules.select(req.element,req.rune);
        if(s.pending>0||s.cooldown>0||s.mana<spell.cost())return;
        s.spell=spell;s.pending=ArcaneRules.CHARGE_TICKS;s.cooldown=ArcaneRules.CHARGE_TICKS+ArcaneRules.RECOVERY_TICKS;
        s.mana-=spell.cost();sync(p,s);
        LOG.info("ARCANE_START player={} element={} rune={} mana={}",p.getGameProfile().getName(),spell.element(),spell.rune(),s.mana);
    }
    public static void tick(PlayerTickEvent.Post ev){
        if(!(ev.getEntity() instanceof ServerPlayer p)||p.connection==null)return;
        if(!enabled(p)){
            State old=states.remove(p);if(old!=null)sync(p,old);return;
        }
        State s=states.computeIfAbsent(p,k->new State());
        if(s.cooldown>0)s.cooldown--;
        if(s.pending>0){
            if(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty()||!p.isAlive()){
                s.mana=Math.min(ArcaneRules.MAX_MANA,s.mana+s.spell.cost());s.pending=0;s.spell=null;sync(p,s);
            } else {
                Vec3 c=origin(p);ServerLevel l=p.serverLevel();
                dust(l,s.spell.element(),c,4,.10);
                if(--s.pending==0){resolve(p,s.spell);s.spell=null;sync(p,s);}
            }
        }
        if(p.tickCount%20==0){if(s.pending==0)s.mana=Math.min(ArcaneRules.MAX_MANA,s.mana+4);sync(p,s);}
    }
    private static Vec3 origin(ServerPlayer p){
        Vec3 dir=p.getLookAngle();Vec3 right=new Vec3(-dir.z,0,dir.x).normalize();
        if(p.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT)right=right.scale(-1);
        return p.getEyePosition().add(dir.scale(.9)).add(right.scale(.24)).add(0,-.28,0);
    }
    private static void dust(ServerLevel l,ArcaneRules.Element e,Vec3 v,int count,double spread){
        int c=e.color;var d=new DustParticleOptions(new Vector3f(((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f),.9f);
        l.sendParticles(d,v.x,v.y,v.z,count,spread,spread,spread,.02);
    }
    private static void line(ServerLevel l,ArcaneRules.Element e,Vec3 a,Vec3 b){
        int n=Math.max(1,Math.min(40,(int)Math.ceil(a.distanceTo(b)*5)));
        for(int i=0;i<=n;i++)dust(l,e,a.lerp(b,i/(double)n),2,.05);
    }
    private static void ring(ServerLevel l,ArcaneRules.Element e,Vec3 c,double radius,boolean upright){
        for(int i=0;i<40;i++){double t=i*Math.PI*2/40;
            Vec3 v=upright?c.add(Math.cos(t)*radius,Math.sin(t)*radius,0):c.add(Math.cos(t)*radius,.1,Math.sin(t)*radius);
            dust(l,e,v,1,.025);
        }
    }
    private static void apply(ServerPlayer p,LivingEntity target,ArcaneRules.Element e,boolean ward){
        switch(e){
            case FIRE -> {if(ward)target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,160));else target.setRemainingFireTicks(Math.max(60,target.getRemainingFireTicks()));}
            case WATER -> {target.clearFire();if(ward)target.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,200));else target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50,0));}
            case WIND -> {if(ward)target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,160));else {Vec3 d=target.position().subtract(p.position()).normalize();target.push(d.x*.55,.22,d.z*.55);}}
            case EARTH -> {if(ward)target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,120));else target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,100,1));}
            case LIGHT -> {target.heal(3);if(ward)target.addEffect(new MobEffectInstance(MobEffects.REGENERATION,100));}
            case SHADOW -> {if(ward)target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,120));else target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,100));}
        }
    }
    private static List<LivingEntity> near(ServerPlayer p,Vec3 c,double radius){
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class,new AABB(c,c).inflate(radius),e->e!=p&&e.isAlive()&&e.distanceToSqr(c)<=radius*radius&&p.hasLineOfSight(e));
    }
    private static void resolve(ServerPlayer p,ArcaneRules.Spell spell){
        ServerLevel l=p.serverLevel();Vec3 a=origin(p),eye=p.getEyePosition(),end=eye.add(p.getLookAngle().scale(10));
        Vec3 hit=l.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
        Vec3 path=hit.subtract(eye);double len2=path.lengthSqr();
        var targets=new ArrayList<>(near(p,eye,11));
        targets.removeIf(e->{Vec3 c=e.position().add(0,e.getBbHeight()*.5,0);double t=len2<1e-6?0:c.subtract(eye).dot(path)/len2;return t<0||t>1||c.distanceToSqr(eye.add(path.scale(t)))>1;});
        targets.sort(Comparator.comparingDouble(e->e.distanceToSqr(eye)));
        LivingEntity first=targets.isEmpty()?null:targets.get(0);Vec3 focus=first==null?hit:first.position().add(0,first.getBbHeight()*.5,0);
        int affected=0;
        switch(spell.rune()){
            case BOLT -> {line(l,spell.element(),a,focus);if(first!=null){apply(p,first,spell.element(),false);affected++;}}
            case SHIELD -> {ring(l,spell.element(),p.position().add(0,.25,0),1.4,false);ring(l,spell.element(),p.position().add(0,1.0,0),1.2,false);apply(p,p,spell.element(),true);affected++;}
            case CHAIN -> {line(l,spell.element(),a,focus);if(first!=null){apply(p,first,spell.element(),false);affected++;Vec3 previous=focus;var extra=new ArrayList<>(near(p,focus,4));extra.remove(first);extra.sort(Comparator.comparingDouble(e->e.distanceToSqr(focus)));for(var e:extra){if(affected>=3)break;Vec3 next=e.position().add(0,e.getBbHeight()*.5,0);line(l,spell.element(),previous,next);apply(p,e,spell.element(),false);previous=next;affected++;}}}
            case FIELD -> {Vec3 c=focus.add(0,-.55,0);ring(l,spell.element(),c,2.5,false);for(var e:near(p,c,2.5)){apply(p,e,spell.element(),false);affected++;}}
            case BURST -> {Vec3 c=p.position().add(0,.6,0);ring(l,spell.element(),c,2,false);dust(l,spell.element(),c,42,.7);for(var e:near(p,c,2.5)){apply(p,e,spell.element(),false);affected++;}}
        }
        LOG.info("ARCANE_RELEASE player={} element={} rune={} affected={}",p.getGameProfile().getName(),spell.element(),spell.rune(),affected);
    }
    private ArcaneCasting(){}
}
