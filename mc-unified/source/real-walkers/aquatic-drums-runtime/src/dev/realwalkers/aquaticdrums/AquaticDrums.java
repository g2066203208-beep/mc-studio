package dev.realwalkers.aquaticdrums;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(AquaticDrums.ID)
public final class AquaticDrums {
    public static final String ID="aquaticdrums";
    static final List<String> PAD_KEYS=List.of("kick","snare","high_tom","mid_tom","floor_tom",
        "hi_hat","crash","ride");
    static final List<String> SUPPORT_KEYS=List.of("hat_bottom","snare_stand","hat_stand","crash_stand",
        "ride_stand","rack_left","rack_right","kick_pedal","hat_pedal","throne","brush_l","brush_r");
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final DeferredItem<DrumStick> STICK=ITEMS.register("stick",()->new DrumStick(new Item.Properties().stacksTo(1)));
    private static final Map<String,DeferredItem<Item>> MODELS=new LinkedHashMap<>();
    private static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS=DeferredRegister.create(Registries.SOUND_EVENT,ID);
    private static final Map<String,java.util.function.Supplier<net.minecraft.sounds.SoundEvent>> PAD_SOUNDS=new LinkedHashMap<>();
    static net.minecraft.sounds.SoundEvent sound(String key){return PAD_SOUNDS.get(key).get();}
    static {
        FishCue.register(ITEMS);
        for(String k:java.util.stream.Stream.concat(PAD_KEYS.stream(),java.util.stream.Stream.of("stick_clack","rim_wood")).toList())PAD_SOUNDS.put(k,SOUNDS.register(k,()->net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ID,k))));
        for(String k:PAD_KEYS) MODELS.put(k,ITEMS.registerSimpleItem("rebuilt_"+k,new Item.Properties().stacksTo(1)));
        for(String k:SUPPORT_KEYS) MODELS.put(k,ITEMS.registerSimpleItem("rebuilt_"+k,new Item.Properties().stacksTo(1)));
        TABS.register("drums",()->CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.aquaticdrums.drums"))
            .icon(()->new ItemStack(STICK.get()))
            .displayItems((params,out)->out.accept(STICK.get())).build());
    }
    static ItemStack model(String key) {return new ItemStack(MODELS.get(key).get());}
    public AquaticDrums(IEventBus bus) {
        ITEMS.register(bus);TABS.register(bus);SOUNDS.register(bus);bus.addListener(DrumInput::register);
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())bus.addListener(DrumInputClient::registerKeys);
    }
    static final class DrumStick extends Item {
        DrumStick(Properties properties){ super(properties); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
            ItemStack stack=user.getItemInHand(hand);
            if(hand!=InteractionHand.MAIN_HAND||user.isSpectator())
                return InteractionResultHolder.pass(stack);

            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
        @Override public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state,Level level,
                                               net.minecraft.core.BlockPos pos,Player user) {
            return false;
        }
    }
}
