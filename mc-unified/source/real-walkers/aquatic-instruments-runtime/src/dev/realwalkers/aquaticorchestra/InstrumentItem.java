package dev.realwalkers.aquaticorchestra;

import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import dev.realwalkers.aquaticorchestra.piano.PianoSession;

public final class InstrumentItem extends Item {
    private static final String PERFORMER = "aquaticorchestra_performer";
    private static final String SESSION = "aquaticorchestra_session";
    // A saved stack must never resume an old performance after a server restart.
    private static final UUID SERVER_SESSION = UUID.randomUUID();

    public InstrumentItem(Properties properties) {
        super(properties);
    }

    public static boolean isPlaying(ItemStack stack, Player player) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if (!(stack.getItem() instanceof InstrumentItem) || data==null) return false;
        var tag=data.copyTag();
        return tag.hasUUID(PERFORMER) && tag.hasUUID(SESSION)
            && (player.level().isClientSide() || SERVER_SESSION.equals(tag.getUUID(SESSION)))
            && player.getUUID().equals(tag.getUUID(PERFORMER));
    }

    private static void clear(ItemStack stack) {
        if (!(stack.getItem() instanceof InstrumentItem)) return;
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if (data==null || !data.contains(PERFORMER)) return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{tag.remove(PERFORMER);tag.remove(SESSION);});
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (player.isSpectator()) return InteractionResultHolder.pass(stack);
        // The saxophone has an explicit local input-driven practice surface,
        // never fall back to its old prerecorded automatic performance.
        var itemId=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this);
        if(itemId.getNamespace().equals(AquaticOrchestra.ID)&&(itemId.getPath().equals("saxophone")||itemId.getPath().equals("trumpet")||itemId.getPath().equals("theremin")||itemId.getPath().equals("trombone")||itemId.getPath().equals("horn")||itemId.getPath().equals("handpan")||itemId.getPath().equals("cello")||itemId.getPath().equals("harp")||itemId.getPath().equals("sampler")||itemId.getPath().equals("recorder")||itemId.getPath().equals("flute")||itemId.getPath().equals("violin")))
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
        int keyboard=PianoSession.kind(stack);
        if (keyboard>=0) {
            if (player instanceof ServerPlayer p) PianoSession.start(p,stack,keyboard);
            player.getCooldowns().addCooldown(this,15);
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
        }
        int guitar=dev.realwalkers.aquaticorchestra.guitar.GuitarSession.kind(stack);
        if (guitar>=0) {
            if (player instanceof ServerPlayer p)
                dev.realwalkers.aquaticorchestra.guitar.GuitarSession.start(p,stack,guitar);
            player.getCooldowns().addCooldown(this,15);
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
        }
        // Vanilla inventory sync replicates the same explicit start/stop to observers.
        if (!level.isClientSide()) {
            if (isPlaying(stack,player)) clear(stack);
            else {
                clear(player.getItemInHand(hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND));
                CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
                    tag.putUUID(PERFORMER,player.getUUID());
                    tag.putUUID(SESSION,SERVER_SESSION);
                });
            }
        }
        // Clicking toggles. Suppress the vanilla rapid repeated-use interval.
        player.getCooldowns().addCooldown(this,15);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
    }

    @Override
    public void inventoryTick(ItemStack stack,Level level,Entity entity,int slot,boolean selected) {
        if (!level.isClientSide() && (!(entity instanceof Player p)
            || !p.isAlive() || p.isSpectator()
            || (p.getMainHandItem()!=stack && p.getOffhandItem()!=stack)
            || !isPlaying(stack,p))) clear(stack);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack,Player player) {
        if (!player.level().isClientSide()) clear(stack);
        return true;
    }
}
