package dev.realwalkers;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** First in-game component editor. Server-owned state; no tick hook or custom packets. */
@EventBusSubscriber(modid="realwalkers", bus=EventBusSubscriber.Bus.GAME)
public final class RobotGrid {
    private static final String KEY="realwalkers_robot_grid_v1";
    enum Part {
        HEAD("头部",2), LEFT_ARM("左臂",2), RIGHT_ARM("右臂",2), TORSO("躯干",4),
        LEFT_LEG("左腿",2), RIGHT_LEG("右腿",2);
        final String title;
        final int rows;
        Part(String title,int rows){this.title=title;this.rows=rows;}
        int cells(){return 8*rows;}
        Module[] options(int cell) {
            if(cell==cells()-1)return new Module[]{Module.ANDESITE,Module.BRASS,Module.COPPER,Module.TRAIN};
            if(this==TORSO && cell==0)return new Module[]{Module.CORE,Module.EMPTY};
            return switch(this) {
                case HEAD -> new Module[]{Module.EMPTY,Module.SENSOR};
                case LEFT_ARM,RIGHT_ARM -> new Module[]{Module.EMPTY,Module.TOOL};
                case TORSO -> new Module[]{Module.EMPTY,Module.SHOULDER,Module.BACK};
                case LEFT_LEG,RIGHT_LEG -> new Module[]{Module.EMPTY,Module.WALK,Module.WHEEL};
            };
        }
        Module[] load(CompoundTag root) {
            int[] ids=root.getIntArray(name());
            Module[] state=new Module[cells()];
            for(int i=0;i<state.length;i++){
                Module[] opts=options(i);
                int id=ids.length==state.length?ids[i]:-1;
                state[i]=Arrays.stream(opts).filter(m->m.ordinal()==id).findFirst().orElse(opts[0]);
            }
            return state;
        }
        void save(CompoundTag root,Module[] state){
            root.putIntArray(name(),Arrays.stream(state).mapToInt(Enum::ordinal).toArray());
        }
    }
    enum Module {
        EMPTY("空格"), ANDESITE("安山模块壳"), BRASS("黄铜模块壳"), COPPER("铜模块壳"), TRAIN("列车模块壳"),
        CORE("机载动力核心"), SENSOR("感应器模块"), TOOL("工具接口"), SHOULDER("肩部扩展支架"),
        BACK("背部挂架"), WALK("步行模块"), WHEEL("车轮模块");
        final String title;
        Module(String title){this.title=title;}
        ItemStack icon(){
            ItemStack stack=new ItemStack(switch(this){
                case EMPTY -> Items.GRAY_STAINED_GLASS_PANE;
                case ANDESITE -> Items.POLISHED_ANDESITE;
                case BRASS -> Items.GOLD_INGOT;
                case COPPER -> Items.COPPER_INGOT;
                case TRAIN -> Items.MINECART;
                case CORE -> Items.FURNACE;
                case SENSOR -> Items.SPYGLASS;
                case TOOL -> Items.IRON_PICKAXE;
                case SHOULDER -> Items.IRON_BARS;
                case BACK -> Items.CHEST;
                case WALK -> Items.LEATHER_BOOTS;
                case WHEEL -> Items.BLACK_CONCRETE;
            });
            stack.set(DataComponents.CUSTOM_NAME,Component.literal(title));
            return stack;
        }
    }
    private static CompoundTag data(Player p) {return p.getPersistentData().getCompound(KEY);}
    @SubscribeEvent public static void onClone(PlayerEvent.Clone e){
        if(e.getOriginal().getPersistentData().contains(KEY))
            e.getEntity().getPersistentData().put(KEY,data(e.getOriginal()).copy());
    }
    @SubscribeEvent public static void register(RegisterCommandsEvent e) {
        var command=Commands.literal("robotgrid").requires(s->s.hasPermission(2))
            .executes(c->open(c.getSource().getPlayerOrException(),Part.TORSO));
        command.then(Commands.argument("part",StringArgumentType.word())
            .suggests((c,b)->{for(Part part:Part.values()) {
                String name=part.name().toLowerCase(Locale.ROOT);
                if(name.startsWith(b.getRemainingLowerCase()))b.suggest(name);
            } return b.buildFuture();})
            .executes(c->{
                String arg=StringArgumentType.getString(c,"part");
                for(Part part:Part.values())if(part.name().equalsIgnoreCase(arg))
                    return open(c.getSource().getPlayerOrException(),part);
                c.getSource().sendFailure(Component.literal("未知部位"));
                return 0;
            }));
        e.getDispatcher().register(command);
    }
    private static int open(ServerPlayer p,Part part){
        p.openMenu(new SimpleMenuProvider((id,inv,player)->new Editor(id,inv,part),
            Component.literal(part.title+" · 8×"+part.rows+" · 左键换模块")));
        return 1;
    }
    static final class Editor extends ChestMenu {
        final Part part;
        final Module[] state;
        final SimpleContainer icons;
        Editor(int id,Inventory inv,Part part){
            this(id,inv,part,new SimpleContainer(9*part.rows));
        }
        private Editor(int id,Inventory inv,Part part,SimpleContainer icons){
            super(part.rows==4?MenuType.GENERIC_9x4:MenuType.GENERIC_9x2,id,inv,icons,part.rows);
            this.part=part;
            this.icons=icons;
            this.state=part.load(data(inv.player));
            for(int i=0;i<state.length;i++)draw(i);
            for(int row=0;row<part.rows;row++){
                ItemStack boundary=new ItemStack(Items.BLACK_STAINED_GLASS_PANE);
                boundary.set(DataComponents.CUSTOM_NAME,Component.literal("格外边界"));
                icons.setItem(9*row+8,boundary);
            }
        }
        private void draw(int i){icons.setItem((i/8)*9+i%8,state[i].icon());}
        @Override public void clicked(int slot,int button,ClickType click,Player p){
            if(!(p instanceof ServerPlayer)|| !p.hasPermissions(2))return;
            if(slot<0 || slot>=9*part.rows || slot%9==8 || click!=ClickType.PICKUP)return;
            int i=(slot/9)*8+slot%9;
            Module[] opts=part.options(i);
            int index=Arrays.asList(opts).indexOf(state[i]);
            state[i]=opts[Math.floorMod(index+(button==1?-1:1),opts.length)];
            CompoundTag root=data(p);
            part.save(root,state);
            p.getPersistentData().put(KEY,root);
            draw(i);
            broadcastChanges();
        }
        @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
    }
    public static void main(String[] args) {
        for(Part p:Part.values()){
            CompoundTag root=new CompoundTag();
            Module[] initial=p.load(root);
            require(initial.length==(p==Part.TORSO?32:16));
            require(initial[initial.length-1]==Module.ANDESITE);
            for(int i=0;i<initial.length;i++){
                initial[i]=p.options(i)[p.options(i).length-1];
            }
            p.save(root,initial);
            require(Arrays.equals(initial,p.load(root)));
            int[] corrupt=new int[p.cells()];
            Arrays.fill(corrupt,Integer.MAX_VALUE);
            root.putIntArray(p.name(),corrupt);
            require(p.load(root)[p.cells()-1]==Module.ANDESITE);
        }
        require(Part.TORSO.load(new CompoundTag())[0]==Module.CORE);
        System.out.println("RobotGrid: 6 parts, geometry, occupied armor/core cells, round-trip, invalid IDs: PASS");
    }
    private static void require(boolean check){if(!check)throw new AssertionError();}
}
