package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.api.station.StationLogic;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.Set;

public final class NativeStations {
    public static final String STORAGE="items";
    public static final StationSchema JUKEBOX=schema(1,SlotRules.DEFAULT.maxStack(1).accepts(s->s.has(DataComponents.JUKEBOX_PLAYABLE)).kept());
    public static final StationSchema BASKET=schema(27,SlotRules.DEFAULT.placed().kept());
    public static final StationSchema FRUIT=schema(8,SlotRules.DEFAULT.kept().accepts(s->s.getItem().canFitInsideContainerItems()));
    public static final StationSchema CELLAR=schema(9,SlotRules.DEFAULT.maxStack(1).kept().accepts(NativeStations::bottle));
    public static final StationSchema TRAY=schema(4,SlotRules.DEFAULT.kept());
    private NativeStations(){}
    private static StationSchema schema(int n,SlotRules rules){return StationSchema.builder().slots(STORAGE,n,rules).build();}
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,path);}
    private static boolean bottle(ItemStack s){
        if(!(s.getItem() instanceof BlockItem item))return false;
        var tag=TagKey.create(Registries.ITEM,ResourceLocation.parse("kaleidoscope_tavern:cellar_cabinet_blocklist"));
        if(s.is(tag))return false;
        // Match upstream BottleBlockItem/BottleBlock inheritance, with no hard dependency.
        return inherits(item.getClass(),"BottleBlockItem")&&inherits(item.getBlock().getClass(),"BottleBlock");
    }
    private static boolean inherits(Class<?> c,String name){
        for(;c!=null;c=c.getSuperclass())if(c.getName().startsWith("com.github.ysbbbbbb.kaleidoscopetavern.")&&c.getSimpleName().equals(name))return true;
        return false;
    }
    static void register(){
        Diegesis.station(id("jukebox")).blocks(Blocks.JUKEBOX).orientation(StationType.Orientation.FIXED).hidesBlock()
            .schema(JUKEBOX).openWhen((p,pos,state)->!p.isShiftKeyDown()&&p.level().getBlockEntity(pos) instanceof StationHost)
            .leaveWhenHurt().register();
        registerOptional("farmers_basket",Set.of("farmersdelight:bamboo_basket","farmersdelight:wooden_basket","farmersdelight:basket"),BASKET,true);
        registerOptional("bamboo_tray",Set.of("kaleidoscope_cookery:bamboo_tray"),TRAY,false);
        CookeryWorkstations.register();
        CookeryWok.register();
        CookeryAppliances.register();
        CookeryOilStations.register();
        CookeryStoveStation.register();
        CookeryUtilityStations.register();
        ServingStations.register();
        TavernAppliances.register();
        registerOptional("fruit_basket",Set.of("kaleidoscope_cookery:fruit_basket"),FRUIT,false);
        registerOptional("cellar_cabinet",Set.of("kaleidoscope_tavern:cellar_cabinet"),CELLAR,false);
    }
    private static void registerOptional(String path,Set<String> ids,StationSchema schema,boolean upward){
        Diegesis.station(id(path)).blocks(()->BuiltInRegistries.BLOCK.stream()
            .filter(b->ids.contains(BuiltInRegistries.BLOCK.getKey(b).toString())).toList())
            .when(state->!upward||(state.hasProperty(BlockStateProperties.FACING)&&state.getValue(BlockStateProperties.FACING)==Direction.UP))
            .orientation(upward?StationType.Orientation.PLAYER:StationType.Orientation.BLOCK)
            .schema(schema).openWhen((p,pos,state)->{
                if(p.isShiftKeyDown()||!(p.level().getBlockEntity(pos) instanceof StationHost))return false;
                return !(p.level().getBlockEntity(pos) instanceof RandomizableContainerBlockEntity c)||c.canOpen(p);
            }).logic(ctx->new StationLogic(){
                @Override public void onOpen(com.pockyl.diegesis.api.station.StationContext context,net.minecraft.world.entity.player.Player p){
                    if(context.blockEntity() instanceof RandomizableContainerBlockEntity c)c.unpackLootTable(p);
                }
            }).leaveWhenHurt().register();
    }
}
