package dev.realwalkers.encounter;

import dev.realwalkers.Walker;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Fictional Godone NPC restraint. A narrow gameplay-law caller must issue a verified case grant. */
@EventBusSubscriber(modid = "realwalkers")
public final class GodoneRestraints {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("realwalkers");
    public static final DeferredItem<Item> ITEM = ITEMS.register("lawful_restraint", RestraintItem::new);
    private static final Map<Walker, Grant> GRANTS = new WeakHashMap<>();
    private static final Map<Walker, UUID> BOUND = new WeakHashMap<>();

    private record Grant(UUID officer, long expires) {}

    private GodoneRestraints() {}

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event)->{
            if(event.getTabKey()==net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)event.accept(ITEM.get());
        });
    }

    /**
     * Server only; issue exclusively after a verified law verdict authorizes this officer to arrest
     * this NPC. No command, item interaction, creative mode, or proximity grants authority.
     */
    public static boolean authorize(LivingEntity officer, Walker target, int ticks) {
        if (!(officer instanceof ServerPlayer || officer instanceof Walker)
                || !touch(officer, target) || target.isLawfullyRestrained()
                || ticks < 1 || ticks > RestraintPolicy.MAX_GRANT_TICKS) return false;
        GRANTS.put(target, new Grant(officer.getUUID(), officer.level().getGameTime() + ticks));
        return true;
    }

    /** NPC officers and players use the same server rule and must have the actual item in main hand. */
    public static boolean arrest(LivingEntity officer, Walker target) {
        if (!touch(officer, target) || !(officer instanceof ServerPlayer || officer instanceof Walker)
                || !officer.getMainHandItem().is(ITEM.get()) || target.isLawfullyRestrained()) return false;
        Grant grant = GRANTS.get(target);
        if (grant == null || !grant.officer().equals(officer.getUUID())
                || !RestraintPolicy.active(officer.level().getGameTime(), grant.expires())) return false;
        GRANTS.remove(target);
        BOUND.put(target, officer.getUUID());
        target.setLawfullyRestrained(true);
        enforce(target);
        return true;
    }

    /** Only the actual officer who restrained this actor can release by item interaction. */
    public static boolean release(LivingEntity officer, Walker target) {
        if (!touch(officer, target) || !officer.getUUID().equals(BOUND.get(target))) return false;
        BOUND.remove(target);
        target.setLawfullyRestrained(false);
        return true;
    }

    /** Called by the server's verified bounty desk, not a client interaction. */
    public static boolean handOverWanted(LivingEntity handler, Walker accused, Walker receiving){
        if(!touch(handler,accused)||!touch(receiving,accused)||!dev.realwalkers.WantedSightWatch.isPolice(receiving)
                ||!handler.getUUID().equals(BOUND.get(accused))||!accused.isLawfullyRestrained())return false;
        BOUND.put(accused,receiving.getUUID());return enforce(accused);
    }

    /** Restore only from the server's exact saved active custody record. */
    static boolean resumeCustody(Walker officer, Walker target) {
        var existing = BOUND.get(target);
        if (existing != null && !existing.equals(officer.getUUID())) return false;
        BOUND.put(target, officer.getUUID());
        target.setLawfullyRestrained(true);
        return enforce(target);
    }

    public static boolean restoreCivicHold(Walker officer, Walker target) { return resumeCustody(officer,target); }

    public static void releaseCivicHold(UUID officer, Walker target) { endCustody(officer,target); }

    static void endCustody(UUID officer, Walker target) {
        if (officer.equals(BOUND.get(target))) {
            BOUND.remove(target);
            target.setLawfullyRestrained(false);
        }
    }

    private static boolean touch(LivingEntity officer, Walker target) {
        if (officer == null || target == null || officer == target || !(target.level() instanceof ServerLevel world)
                || !world.getServer().isSameThread()) return false;
        return RestraintPolicy.mayTouch(officer.level() == target.level(),
                officer.isAlive() && !officer.isSpectator() && target.isAlive()
                    && !target.isPassenger() && !target.isVehicle() && !target.isSleeping()
                    && (!(officer instanceof Walker walker) || !walker.isLawfullyRestrained()),
                officer.hasLineOfSight(target), officer.distanceToSqr(target));
    }

    public static boolean blocksManualActions(LivingEntity actor) {
        return actor instanceof Walker walker && (walker.isLawfullyRestrained() || CityCustody.blocksPrisonerActions(walker));
    }

    /** No no-AI/no-gravity flag; ordinary movement and path navigation remain functional. */
    public static boolean enforce(Walker actor) {
        if (!actor.isLawfullyRestrained()) return false;
        if (actor.isUsingItem()) actor.stopUsingItem();
        if (actor.getTarget() != null) actor.setTarget(null);
        return true;
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() != null && blocksManualActions(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && blocksManualActions(attacker)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onExactInteraction(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!(event.getTarget() instanceof Walker target) || event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().is(ITEM.get())) return;
        event.setCancellationResult(handleItem(event.getEntity(), target));
        event.setCanceled(true);
    }

    private static InteractionResult handleItem(Player player, Walker walker) {
        if (!(player instanceof ServerPlayer officer)) return InteractionResult.SUCCESS;
        boolean freeing = walker.isLawfullyRestrained();
        boolean success = freeing ? release(officer, walker) : arrest(officer, walker);
        officer.displayClientMessage(Component.translatable("message.realwalkers.restraint."
                + (success ? (freeing ? "released" : "applied") : "not_authorized")), true);
        return InteractionResult.CONSUME;
    }

    private static final class RestraintItem extends Item {
        RestraintItem() { super(new Properties().stacksTo(1)); }

        @Override
        public InteractionResult interactLivingEntity(ItemStack item, Player player,
                LivingEntity entity, InteractionHand hand) {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Walker walker)) return InteractionResult.PASS;
            return handleItem(player, walker);
        }
    }
}
