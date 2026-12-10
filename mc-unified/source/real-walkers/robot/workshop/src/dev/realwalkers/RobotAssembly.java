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
    private RobotAssembly(){}
    record Edit(int cell,int inventory) implements CustomPacketPayload {
        static final Type<Edit> TYPE=new Type<>(id("robot_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of(
            (b,p)->{b.writeByte(p.cell);b.writeByte(p.inventory);},b->new Edit(b.readByte(),b.readByte()));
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
    }
    static int open(ServerPlayer p){return receive(p,new Edit(-1,-1));}
    private static int receive(ServerPlayer p,Edit e){
        if(p.isSpectator())return 0;
        long now=p.serverLevel().getGameTime();
        Long prior=last.get(p);
        if(prior!=null&&prior==now)return 0;
        last.put(p,now);
        var back=p.server.getLevel(RobotWorkshop.LEVEL);
        if(back==null){p.sendSystemMessage(Component.literal("后台装配维度尚未加载。"));return 0;}
        BlockPos origin=RobotWorkshop.assemblyOrigin(p);
        if(e.cell>=0&&e.cell<CELLS.length){
            BlockPos spot=CELLS[e.cell].world(origin);
            var old=back.getBlockState(spot);
            if(e.inventory==-1&&!old.isAir()){
                ItemStack refund=new ItemStack(old.getBlock().asItem());
                if(!refund.isEmpty()){
                    if(p.getInventory().getFreeSlot()<0&&!p.getAbilities().instabuild&&p.getInventory().getSlotWithRemainingSpace(refund)<0){
                        p.sendSystemMessage(Component.literal("背包满了，方块没拆。"));
                    }else if(back.setBlock(spot,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)){
                        if(!p.getAbilities().instabuild&&!p.getInventory().add(refund))p.drop(refund,false);
                    }
                }
            }else if(e.inventory>=0&&e.inventory<36){
                var stack=p.getInventory().getItem(e.inventory);
                if(!stack.isEmpty()&&stack.getItem() instanceof BlockItem bi
                    && stack.getComponentsPatch().isEmpty() && !bi.getBlock().defaultBlockState().isAir()){
                    ItemStack refund=new ItemStack(old.getBlock().asItem());
                    boolean changing=old.getBlock()!=bi.getBlock();
                    boolean canRefund=old.isAir()||!refund.isEmpty()&&(p.getAbilities().instabuild
                        ||stack.getCount()==1||p.getInventory().getFreeSlot()>=0||p.getInventory().getSlotWithRemainingSpace(refund)>=0);
                    if(!canRefund)p.sendSystemMessage(Component.literal("背包没有空间放拆下来的方块。"));
                    else if(changing&&back.setBlock(spot,bi.getBlock().defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)){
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
        return 1;
    }
    public static void main(String[] args){
        var unique=new java.util.HashSet<BlockPos>();
        for(Cell c:CELLS)unique.add(c.world(BlockPos.ZERO));
        if(unique.size()!=32)throw new AssertionError();
        System.out.println("ROBOT_ASSEMBLY_OK 32 unique block cells");
    }
}
