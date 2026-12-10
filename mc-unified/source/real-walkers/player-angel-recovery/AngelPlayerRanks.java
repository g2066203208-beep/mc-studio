package dev.realwalkers;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Angel appearance and its server-authoritative survival rules. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.GAME)
public final class AngelPlayerRanks {
    private static final String NAME="rw_angel_rank_v1";
    private static final Set<net.minecraft.server.network.ServerGamePacketListenerImpl> ANNOUNCED=Collections.newSetFromMap(new WeakHashMap<>());
    private static final String FLIGHT_OWNED="rw_angel_flight_owned",EFFECTS_NEUTRAL="rw_angel_effects_neutral";
    private static final boolean TRACE=Boolean.getBoolean("realwalkers.angel.traceSurvival");
    private AngelPlayerRanks(){}
    public static boolean angelForm(Player p){return !RobotBody.active(p)&&wings(p)>0;}
    static int effectiveWings(Player p){return RobotBody.active(p)?0:wings(p);}
    static boolean wingFlight(int count){return count>=2;}
    private static void glide(ServerPlayer p){
        if(p.onGround()||p.isInWater()||p.isPassenger()||p.isShiftKeyDown()||p.getAbilities().flying)return;
        var motion=p.getDeltaMovement();
        if(motion.y<-.28){
            p.setDeltaMovement(motion.x,-.28,motion.z);
            p.hurtMarked=true;
        }
    }
    @SubscribeEvent
    public static void fall(net.neoforged.neoforge.event.entity.living.LivingFallEvent e){
        if(e.getEntity() instanceof ServerPlayer p&&wingFlight(effectiveWings(p))){
            e.setDamageMultiplier(0);
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("Angel paired-wing fall blocked: distance={}",e.getDistance());
        }
    }
    private static void syncEffects(ServerPlayer p,boolean active){
        if(active){
            if(p.addTag(EFFECTS_NEUTRAL))for(var effect:p.getActiveEffects())
                effect.getEffect().value().removeAttributeModifiers(p.getAttributes());
        }else if(p.removeTag(EFFECTS_NEUTRAL)){
            for(var effect:p.getActiveEffects())
                effect.getEffect().value().addAttributeModifiers(p.getAttributes(),effect.getAmplifier());
        }
    }
    private static void syncFlight(ServerPlayer p,boolean active){
        var abilities=p.getAbilities();
        if(active){
            if(!abilities.mayfly){
                p.addTag(FLIGHT_OWNED);
                abilities.mayfly=true;
                p.onUpdateAbilities();
                if(TRACE)com.mojang.logging.LogUtils.getLogger().info("Angel flight granted to {}",p.getGameProfile().getName());
            }
        }else if(p.removeTag(FLIGHT_OWNED)&&!p.isCreative()&&!p.isSpectator()){
            abilities.mayfly=false;
            abilities.flying=false;
            p.onUpdateAbilities();
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("Angel flight restored to survival for {}",p.getGameProfile().getName());
        }
    }
    @SubscribeEvent public static void survival(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        int count=effectiveWings(p);
        syncFlight(p,wingFlight(count));
        syncEffects(p,count>0);
        if(count==0)return;
        if(count==1)glide(p);
        if(p.getHealth()<p.getMaxHealth()&&!p.isDeadOrDying())p.setHealth(p.getMaxHealth());
        if(p.getAirSupply()<p.getMaxAirSupply())p.setAirSupply(p.getMaxAirSupply());
        if(p.getTicksFrozen()>0)p.setTicksFrozen(0);
        if(p.isOnFire())p.clearFire();
        var hunger=p.getFoodData();
        if(hunger.getFoodLevel()<20)hunger.setFoodLevel(20);
        if(hunger.getSaturationLevel()<20)hunger.setSaturation(20);
        hunger.setExhaustion(0);

    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void keepAlive(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event){
        if(event.getEntity() instanceof ServerPlayer p&&angelForm(p)){
            float before=event.getNewDamage();
            if(wingFlight(effectiveWings(p))&&event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FALL))
                event.setNewDamage(0);
            else if(before>=p.getHealth())event.setNewDamage(Math.max(0,p.getHealth()-1f));
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("Angel normal hit reaction: incoming={} applied={} source={}",before,event.getNewDamage(),event.getSource().getMsgId());
        }
    }
    public static int wings(Player player){
        return SharedCharacterProfile.read(player).angelWings();
    }
    static int rawRank(Player p){return rank(p,objective(p.getScoreboard(),false));}
    private static ScoreHolder holder(Player p){return ScoreHolder.forNameOnly(p.getUUID().toString());}
    private static int rank(Player p,Objective objective){
        if(objective==null)return 0;
        var score=p.getScoreboard().getPlayerScoreInfo(holder(p),objective);
        return score==null?0:score.value();
    }
    private static Objective objective(Scoreboard score,boolean create){
        Objective o=score.getObjective(NAME);
        return o!=null||!create?o:score.addObjective(NAME,ObjectiveCriteria.DUMMY,
            Component.literal("Real Walkers angel rank"),ObjectiveCriteria.RenderType.INTEGER,false,null);
    }
    private static void send(ServerPlayer observer,Player subject){
        var objective=objective(observer.getScoreboard(),true);
        if(ANNOUNCED.add(observer.connection))
            observer.connection.send(new ClientboundSetObjectivePacket(objective,ClientboundSetObjectivePacket.METHOD_ADD));
        observer.connection.send(new ClientboundSetScorePacket(holder(subject).getScoreboardName(),NAME,rank(subject,objective),
            Optional.empty(),Optional.empty()));
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("angelrank").requires(s->s.hasPermission(2))
            .then(Commands.argument("player",EntityArgument.player())
                .then(Commands.argument("rank",IntegerArgumentType.integer(0,6)).executes(c->{
                    ServerPlayer player=EntityArgument.getPlayer(c,"player");
                    int value=IntegerArgumentType.getInteger(c,"rank");
                    var score=player.getScoreboard();
                    var objective=objective(score,true);
                    if(value==0)score.resetSinglePlayerScore(holder(player),objective);
                    else {
                        RobotBody.leaveForAngel(player);
                        PlayerNightmareState.clearPreview(player);
                        score.getOrCreatePlayerScore(holder(player),objective).set(value);
                    }
                    syncFlight(player,wingFlight(effectiveWings(player)));
                    syncEffects(player,angelForm(player));
                    for(ServerPlayer observer:c.getSource().getServer().getPlayerList().getPlayers())send(observer,player);
                    c.getSource().sendSuccess(()->Component.literal(value==0
                        ?"天使预览已退出，恢复所属阵营。":"天使形态 "+value+" 阶。"+(value>=2?"双击跳跃起飞，免疫摔伤。":"单翼只可滑翔，不能起飞。")),true);
                    return 1;
                }))));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer self){
            for(ServerPlayer subject:self.server.getPlayerList().getPlayers())send(self,subject);
            send(self,self);
        }
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer self){
            // Same vanilla play connection and client scoreboard survive respawn.
            // Announce once per play connection, independent of ServerPlayer instance.
            for(ServerPlayer subject:self.server.getPlayerList().getPlayers())send(self,subject);
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event){
        if(event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer subject)send(observer,subject);
    }
}
