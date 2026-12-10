package dev.realwalkers;

import java.util.ArrayList;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** UI transactions target the owner's backend room. The live player never changes dimension. */
@EventBusSubscriber(modid="realwalkers")
public final class RobotAssembly {
    record Cell(int x,int y,int z,String part) {
        BlockPos world(BlockPos center){return center.offset(x,y,z);}
    }
    static final Cell[] CELLS;
    // Assembly still edits the body; activating installed blocks is paused.
    static final boolean BODY_USE_ENABLED=false;
    static final int USE_INSTALLED_BLOCK=-64;
    static {
        var cells=new ArrayList<Cell>();
        for(int x=0;x<2;x++)for(int y=8;y<10;y++)for(int z=0;z<2;z++)cells.add(new Cell(x,y,z,"头部"));
        for(int x=0;x<2;x++)for(int y=4;y<8;y++)cells.add(new Cell(x,y,0,"躯干"));
        for(int x:new int[]{-1,2})for(int y=4;y<8;y++)cells.add(new Cell(x,y,0,x<0?"左臂":"右臂"));
        for(int x=0;x<2;x++)for(int y=0;y<4;y++)cells.add(new Cell(x,y,0,x==0?"左腿":"右腿"));
        CELLS=cells.toArray(Cell[]::new);
    }
    private static final WeakHashMap<ServerPlayer,Long> last=new WeakHashMap<>();
    static volatile View delivered;
    private record Remote(net.minecraft.server.level.ServerLevel level,BlockPos spot,Block block,
        net.minecraft.world.inventory.AbstractContainerMenu menu){}
    private static final WeakHashMap<ServerPlayer,Remote> remote=new WeakHashMap<>();
    public static boolean permitsMenu(net.minecraft.world.entity.player.Player actor,
            net.minecraft.world.level.Level level,BlockPos spot,Block expected){
        if(!(actor instanceof ServerPlayer p))return false;
        Remote r=remote.get(p);
        return r!=null&&r.menu==p.containerMenu&&r.level==level&&r.spot.equals(spot)
            &&r.block==expected&&level.getBlockState(spot).is(expected);
    }
    private RobotAssembly(){}
    record Edit(int cell,int inventory) implements CustomPacketPayload {
        static final Type<Edit> TYPE=new Type<>(id("robot_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of(
            (b,p)->{b.writeByte(p.cell);b.writeByte(p.inventory);},b->{int cell=b.readUnsignedByte();return new Edit(cell==255?-1:cell,b.readByte());});
        public Type<Edit> type(){return TYPE;}
    }
    record View(boolean open,int[] blocks) implements CustomPacketPayload {
        static final Type<View> TYPE=new Type<>(id("robot_view"));
        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of(
            (b,p)->{b.writeBoolean(p.open);for(int v:p.blocks)b.writeVarInt(v);},b->{
                boolean open=b.readBoolean();int[] a=new int[CELLS.length];for(int i=0;i<a.length;i++)a[i]=b.readVarInt();return new View(open,a);
            });
        public Type<View> type(){return TYPE;}
    }
    private static ResourceLocation id(String k){return ResourceLocation.fromNamespaceAndPath("realwalkers",k);}
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("1");
        r.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->{if(c.player() instanceof ServerPlayer s)c.enqueueWork(()->receive(s,p));});
        r.playToClient(View.TYPE,View.CODEC,(p,c)->c.enqueueWork(()->delivered=p));
        r.playToClient(RobotBody.Sync.TYPE,RobotBody.Sync.CODEC,(p,c)->{
            c.enqueueWork(()->RobotBody.acceptClient(c.player(),p));
        });
    }
    static boolean wrench(ItemStack s){
        return !s.isEmpty() && ResourceLocation.fromNamespaceAndPath("create","wrench").equals(BuiltInRegistries.ITEM.getKey(s.getItem()));
    }
    static boolean pickableItem(ItemStack s){return !s.isEmpty()&&(s.getItem() instanceof BlockItem||wrench(s));}
    static int open(ServerPlayer p){return receive(p,new Edit(-1,-1));}
    static int[] readBody(ServerPlayer p){
        var back=p.server.getLevel(RobotWorkshop.LEVEL);
        if(back==null)return null;
        var origin=RobotWorkshop.assemblyOrigin(p);int[] state=new int[CELLS.length];
        for(int i=0;i<CELLS.length;i++)state[i]=Block.getId(back.getBlockState(CELLS[i].world(origin)));
        return state;
    }
    private static final int ASSEMBLY_FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static boolean samePart(Cell anchor,BlockPos origin,BlockPos target){
        for(Cell c:CELLS)if(c.part().equals(anchor.part())&&c.world(origin).equals(target))return true;
        return false;
    }
    private static void installBed(ServerPlayer p,net.minecraft.server.level.ServerLevel level,BlockPos origin,
            Cell cell,BlockPos foot,net.minecraft.world.level.block.BedBlock bed,ItemStack item){
        if(!level.getBlockState(foot).isAir()){
            p.sendSystemMessage(Component.literal("先腾出床尾和床头的格子。"));return;
        }
        var f=p.getDirection();
        for(var dir:new net.minecraft.core.Direction[]{f,f.getClockWise(),f.getCounterClockWise(),f.getOpposite()}){
            var head=foot.relative(dir);
            if(!samePart(cell,origin,head)||!level.getBlockState(head).isAir())continue;
            var state=bed.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING,dir);
            var part=net.minecraft.world.level.block.BedBlock.PART;
            var hp=net.minecraft.world.level.block.state.properties.BedPart.HEAD;
            var fp=net.minecraft.world.level.block.state.properties.BedPart.FOOT;
            if(!level.setBlock(foot,state.setValue(part,fp),ASSEMBLY_FLAGS))return;
            if(!level.setBlock(head,state.setValue(part,hp),ASSEMBLY_FLAGS)){
                level.setBlock(foot,Blocks.AIR.defaultBlockState(),ASSEMBLY_FLAGS);return;
            }
            if(!p.getAbilities().instabuild)item.shrink(1);
            com.mojang.logging.LogUtils.getLogger().info("Robot bed installed foot={} head={}",foot,head);
            return;
        }
        p.sendSystemMessage(Component.literal("床需要同一部位的两格水平相邻空位。"));
    }
    private static boolean removeBedPair(net.minecraft.server.level.ServerLevel level,BlockPos origin,Cell cell,
            BlockPos source,net.minecraft.world.level.block.state.BlockState state){
        var part=net.minecraft.world.level.block.BedBlock.PART;
        var facing=net.minecraft.world.level.block.BedBlock.FACING;
        var dir=state.getValue(facing);
        var peer=source.relative(state.getValue(part)==net.minecraft.world.level.block.state.properties.BedPart.FOOT?dir:dir.getOpposite());
        if(!level.setBlock(source,Blocks.AIR.defaultBlockState(),ASSEMBLY_FLAGS))return false;
        if(samePart(cell,origin,peer)){
            var other=level.getBlockState(peer);
            if(other.is(state.getBlock())&&other.getValue(facing)==dir&&other.getValue(part)!=state.getValue(part)){
                if(!level.setBlock(peer,Blocks.AIR.defaultBlockState(),ASSEMBLY_FLAGS)){
                    level.setBlock(source,state,ASSEMBLY_FLAGS);return false;
                }
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("Robot bed removed source={} paired={}",source,peer);
        return true;
    }
    // High cell bits optionally encode the clicked face; -1 still opens the screen.
    static int facingCell(int cell,net.minecraft.core.Direction face){
        return face==null?cell:cell+CELLS.length*(face.get3DDataValue()+1);
    }
    private static net.minecraft.world.level.block.state.BlockState oriented(
            net.minecraft.world.level.block.state.BlockState state,net.minecraft.core.Direction face,
            net.minecraft.core.Direction fallback){
        var horizontal=face.getAxis().isHorizontal()?face:fallback;
        var f=net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        var hf=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        var a=net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
        var ha=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS;
        if(state.hasProperty(f)&&f.getPossibleValues().contains(face))return state.setValue(f,face);
        if(state.hasProperty(hf))return state.setValue(hf,horizontal);
        if(state.hasProperty(a))return state.setValue(a,face.getAxis());
        if(state.hasProperty(ha))return state.setValue(ha,horizontal.getAxis());
        return state;
    }
    private static int receive(ServerPlayer p,Edit e){
        if(p.isSpectator()||(!BODY_USE_ENABLED&&e.inventory==USE_INSTALLED_BLOCK))return 0;
        long now=p.serverLevel().getGameTime();
        Long prior=last.get(p);
        if(prior!=null&&prior==now)return 0;
        last.put(p,now);
        var back=p.server.getLevel(RobotWorkshop.LEVEL);
        if(back==null){p.sendSystemMessage(Component.literal("后台装配维度尚未加载。"));return 0;}
        BlockPos origin=RobotWorkshop.assemblyOrigin(p);
        int faceSlot=e.cell<0?0:e.cell/CELLS.length;
        if(faceSlot>6)return 0;
        var chosen=faceSlot==0?null:net.minecraft.core.Direction.from3DDataValue(faceSlot-1);
        if(e.cell>=0)e=new Edit(e.cell%CELLS.length,e.inventory);
        if(e.cell>=0&&e.cell<CELLS.length){
            BlockPos spot=CELLS[e.cell].world(origin);
            var old=back.getBlockState(spot);
            var atEntity=back.getBlockEntity(spot);
            int inv=e.inventory<=-2&&e.inventory>=-37?-2-e.inventory:e.inventory;
            var selected=inv>=0&&inv<36?p.getInventory().getItem(inv):ItemStack.EMPTY;
            var side=chosen==null?net.minecraft.core.Direction.NORTH:chosen;
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(spot),side,spot,false);
            var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
            if(e.inventory==USE_INSTALLED_BLOCK){
                if(old.getBlock() instanceof net.minecraft.world.level.block.BedBlock){
                    p.sendSystemMessage(Component.literal("床的睡觉和复活点联动还未启用。"));
                    return 0;
                }
                var menu=old.getMenuProvider(back,spot);
                if(menu==null&&atEntity instanceof net.minecraft.world.MenuProvider provider)menu=provider;
                if(menu!=null){
                    if(p.openMenu(menu).isPresent())remote.put(p,new Remote(back,spot,old.getBlock(),p.containerMenu));
                    return 1;
                }
                if(old.getBlock() instanceof net.minecraft.world.level.block.LeverBlock
                        ||old.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock){
                    old.useWithoutItem(back,p,hit);
                }else p.sendSystemMessage(Component.literal("这个方块的专用交互尚未接入。"));
            }else if(e.inventory==-65&&!old.isAir()&&!(old.getBlock() instanceof net.minecraft.world.level.block.BedBlock)){
                var rotated=chosen==null?old.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90):oriented(old,side,p.getDirection());
                if(rotated!=old)back.setBlock(spot,rotated,ASSEMBLY_FLAGS);
            }else if(!old.isAir()&&wrench(selected)
                    &&old.getBlock() instanceof com.simibubi.create.content.equipment.wrench.IWrenchable w){
                var context=new net.minecraft.world.item.context.UseOnContext(back,p,hand,selected,hit);
                if(e.inventory<=-2){
                    // Calling an encased block's original method unwraps it rather than deleting the shaft.
                    if(!(atEntity instanceof net.minecraft.world.Container c)||c.isEmpty())w.onSneakWrenched(old,context);
                }else w.onWrenched(old,context);
            }else if(!old.isAir()&&e.inventory>=0&&selected.getItem() instanceof BlockItem bi
                && old.getBlock() instanceof com.simibubi.create.content.decoration.encasing.EncasableBlock enc
                && BuiltInRegistries.BLOCK.getKey(bi.getBlock()).getPath().endsWith("_casing")){
                enc.tryEncase(old,back,spot,selected,p,hand,hit);
            }else if(atEntity instanceof net.minecraft.world.Container c&&!c.isEmpty()){
                p.sendSystemMessage(Component.literal("先把箱子或容器清空，再拆换。"));
            }else if(e.inventory==-1&&!old.isAir()){
                ItemStack refund=new ItemStack(old.getBlock().asItem());
                if(!refund.isEmpty()){
                    if(p.getInventory().getFreeSlot()<0&&!p.getAbilities().instabuild&&p.getInventory().getSlotWithRemainingSpace(refund)<0){
                        p.sendSystemMessage(Component.literal("背包满了，方块没拆。"));
                    }else if(old.getBlock() instanceof net.minecraft.world.level.block.BedBlock
                            ? removeBedPair(back,origin,CELLS[e.cell],spot,old)
                            : back.setBlock(spot,Blocks.AIR.defaultBlockState(),ASSEMBLY_FLAGS)){
                        if(!p.getAbilities().instabuild&&!p.getInventory().add(refund))p.drop(refund,false);
                    }
                }
            }else if(e.inventory>=0&&selected.getItem() instanceof BlockItem bi
                    && bi.getBlock() instanceof net.minecraft.world.level.block.BedBlock bed && selected.getComponentsPatch().isEmpty()){
                installBed(p,back,origin,CELLS[e.cell],spot,bed,selected);
            }else if(e.inventory>=0&&old.getBlock() instanceof net.minecraft.world.level.block.BedBlock){
                p.sendSystemMessage(Component.literal("先拆下整张床，再放其他方块。"));
            }else if(e.inventory>=0&&e.inventory<36){
                var stack=p.getInventory().getItem(e.inventory);
                if(!stack.isEmpty()&&stack.getItem() instanceof BlockItem bi
                    && stack.getComponentsPatch().isEmpty() && !bi.getBlock().defaultBlockState().isAir()){
                    ItemStack refund=new ItemStack(old.getBlock().asItem());
                    var next=chosen==null?bi.getBlock().defaultBlockState():oriented(bi.getBlock().defaultBlockState(),side,p.getDirection());
                    boolean changing=old.getBlock()!=bi.getBlock();
                    if(!changing&&next!=old)back.setBlock(spot,next,ASSEMBLY_FLAGS);
                    boolean canRefund=old.isAir()||!refund.isEmpty()&&(p.getAbilities().instabuild
                        ||stack.getCount()==1||p.getInventory().getFreeSlot()>=0||p.getInventory().getSlotWithRemainingSpace(refund)>=0);
                    if(!canRefund)p.sendSystemMessage(Component.literal("背包没有空间放拆下来的方块。"));
                    else if(changing&&back.setBlock(spot,next,ASSEMBLY_FLAGS)){
                        if(!p.getAbilities().instabuild){
                            stack.shrink(1);
                            if(!refund.isEmpty()&&!p.getInventory().add(refund))p.drop(refund,false);
                        }
                        com.mojang.logging.LogUtils.getLogger().info("Robot assembly saved block cell={} position={} block={}",e.cell,spot,BuiltInRegistries.BLOCK.getKey(bi.getBlock()));
                    }
                }
            }
            p.inventoryMenu.broadcastChanges();
        }
        int[] state=new int[CELLS.length];
        for(int i=0;i<CELLS.length;i++)state[i]=Block.getId(back.getBlockState(CELLS[i].world(origin)));
        PacketDistributor.sendToPlayer(p,new View(e.cell<0,state));
        if(p.getTags().contains(RobotBody.TAG))RobotBody.apply(p,state);
        return 1;
    }
    public static void main(String[] args){
        var unique=new java.util.HashSet<BlockPos>();
        for(Cell c:CELLS)unique.add(c.world(BlockPos.ZERO));
        if(unique.size()!=32)throw new AssertionError();
        System.out.println("ROBOT_ASSEMBLY_OK 32 unique block cells");
    }
}
