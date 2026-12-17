package dev.realwalkers;

import com.mojang.serialization.MapCodec;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Immutable visual sample only: there are no slots, drops or item-extraction paths for icons. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class SeatIconPlinth extends BaseEntityBlock {
    public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","seat_icon_plinth");
    private static final ResourceLocation CLOUD=ResourceLocation.fromNamespaceAndPath("angel_cloud_gate","cloud_block");
    public static SeatIconPlinth BLOCK;
    public static BlockEntityType<Icon> TYPE;
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private static final MapCodec<SeatIconPlinth> CODEC=simpleCodec(SeatIconPlinth::new);
    private static final VoxelShape OUTLINE=Shapes.or(Block.box(4,0,4,12,2,12),Block.box(6,2,6,10,3,10));
    private SeatIconPlinth(Properties p){super(p);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));}
    @SubscribeEvent public static void register(RegisterEvent e){
        e.register(Registries.BLOCK,ID,()->BLOCK=new SeatIconPlinth(Properties.of().strength(0.8f,15).noOcclusion().sound(SoundType.WOOL)));
        e.register(Registries.ITEM,ID,()->new BlockItem(BLOCK,new Item.Properties()));
        e.register(Registries.BLOCK_ENTITY_TYPE,ID,()->TYPE=BlockEntityType.Builder.of(Icon::new,BLOCK).build(null));
    }
    @SubscribeEvent public static void creative(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)e.accept(BLOCK);}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return OUTLINE;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Icon(p,s);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity placer,ItemStack held){
        if(!l.isClientSide&&placer instanceof ServerPlayer who&&l.getBlockEntity(p) instanceof Icon icon){
            icon.owner=who.getUUID();icon.setChanged();
        }
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        if(held.isEmpty()||player.isSpectator())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(player instanceof ServerPlayer who&&l.getBlockEntity(p) instanceof Icon icon&&icon.editable(who)){
            icon.sample(held);
        }
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(!player.isShiftKeyDown()||player.isSpectator()||!player.getMainHandItem().isEmpty()||!player.getOffhandItem().isEmpty())return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;
        if(player instanceof ServerPlayer who&&l.getBlockEntity(p) instanceof Icon icon&&icon.editable(who))icon.sample(ItemStack.EMPTY);
        return InteractionResult.CONSUME;
    }
    /**
     * Hall-only server placement; the caller has already allocated a nonsealed position and supplies
     * the real registered deity icon (or EMPTY for an unassigned position). Never takes an inventory item.
     */
    public static boolean placeHall(ServerLevel l,BlockPos p,Direction face,ItemStack graphic){
        if(BLOCK==null||!l.getServer().isSameThread()||!face.getAxis().isHorizontal()||l.isOutsideBuildHeight(p)||!l.hasChunkAt(p))return false;
        var existing=l.getBlockState(p);
        if(existing.is(BLOCK)){
            if(!(l.getBlockEntity(p) instanceof Icon icon)||!icon.hall)return false;
        }else if(!existing.isAir()&&!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(existing.getBlock()).equals(CLOUD))return false;
        var state=BLOCK.defaultBlockState().setValue(FACING,face);
        if(!existing.equals(state)&&!l.setBlock(p,state,Block.UPDATE_ALL))return false;
        if(!(l.getBlockEntity(p) instanceof Icon icon))return false;
        icon.owner=null;icon.hall=true;icon.sample(graphic);icon.setChanged();return true;
    }
    /** Copy only model-relevant fields, never player names, container contents, books or arbitrary mod tags. */
    static ItemStack normalize(ItemStack sample){
        if(sample.isEmpty())return ItemStack.EMPTY;
        var visual=new ItemStack(sample.getItem());
        copyComponent(visual,sample,DataComponents.CUSTOM_MODEL_DATA);
        copyComponent(visual,sample,DataComponents.DYED_COLOR);
        copyComponent(visual,sample,DataComponents.POTION_CONTENTS);
        copyComponent(visual,sample,DataComponents.TRIM);
        copyComponent(visual,sample,DataComponents.BASE_COLOR);
        copyComponent(visual,sample,DataComponents.BANNER_PATTERNS);
        copyComponent(visual,sample,DataComponents.MAP_COLOR);
        return visual;
    }
    private static <T> void copyComponent(ItemStack into,ItemStack from,net.minecraft.core.component.DataComponentType<T> type){
        var value=from.get(type);if(value!=null)into.set(type,value);
    }
    public static final class Icon extends BlockEntity {
        private UUID owner;
        private boolean hall;
        ItemStack graphic=ItemStack.EMPTY;
        Icon(BlockPos p,BlockState s){super(TYPE,p,s);}
        boolean editable(ServerPlayer p){return !p.isSpectator()&&SeatIconPlinthPolicy.permitsEdit(owner,hall,p.getUUID(),p.hasPermissions(2));}
        void sample(ItemStack sample){
            var next=normalize(sample);
            if(ItemStack.matches(graphic,next))return;
            graphic=next;
            setChanged();
            if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.saveAdditional(tag,lookup);
            if(owner!=null)tag.putUUID("Owner",owner);
            if(hall)tag.putBoolean("Hall",true);
            writeGraphic(tag,lookup);
        }
        void writeGraphic(CompoundTag tag,HolderLookup.Provider lookup){if(!graphic.isEmpty())tag.put("Graphic",graphic.save(lookup));}
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.loadAdditional(tag,lookup);
            owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;
            hall=tag.getBoolean("Hall");
            graphic=normalize(ItemStack.parseOptional(lookup,tag.getCompound("Graphic")));
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
            var tag=new CompoundTag();writeGraphic(tag,lookup);return tag;
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
    @EventBusSubscriber(modid="realwalkers")
    public static final class Guards {
        @SubscribeEvent public static void breakHall(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e){
            if(e.getLevel().getBlockEntity(e.getPos()) instanceof Icon icon&&icon.hall&&!e.getPlayer().hasPermissions(2))e.setCanceled(true);
        }
    }
}
