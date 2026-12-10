package dev.realwalkers;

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
@EventBusSubscriber(modid="realwalkers")
public final class RobotGrid {
    private static final String KEY="realwalkers_robot_surface_v2";
    enum Face {
        FRONT("正面"), BACK("背面"), LEFT("左面"), RIGHT("右面"), TOP("顶面"), BOTTOM("底面");
        final String label;
        Face(String label){this.label=label;}
    }
    enum Part {
        HEAD("头部",8,8,8), LEFT_ARM("左臂",4,12,4), RIGHT_ARM("右臂",4,12,4),
        TORSO("躯干",8,12,4), LEFT_LEG("左腿",4,12,4), RIGHT_LEG("右腿",4,12,4);
        final String title;
        final int width,height,depth;
        Part(String title,int width,int height,int depth){
            this.title=title;this.width=width;this.height=height;this.depth=depth;
        }
        Surface surface(Face face){
            return switch(face){
                case FRONT,BACK -> new Surface(width,height);
                case LEFT,RIGHT -> new Surface(depth,height);
                case TOP,BOTTOM -> new Surface(width,depth);
            };
        }
        Module[] options(Face face,int cell){
            Module extra=switch(this){
                case HEAD -> face==Face.FRONT?(cell<2?Module.EYE:Module.MOUTH):Module.SENSOR;
                case LEFT_ARM,RIGHT_ARM -> Module.TOOL;
                case TORSO -> switch(face){
                    case FRONT -> cell==0?Module.CORE:Module.EMPTY;
                    case BACK -> Module.BACK;
                    case LEFT,RIGHT,TOP -> Module.SHOULDER;
                    case BOTTOM -> Module.EMPTY;
                };
                case LEFT_LEG,RIGHT_LEG -> face==Face.BOTTOM?Module.WHEEL:Module.WALK;
            };
            Module[] armor={Module.ANDESITE,Module.BRASS,Module.COPPER,Module.TRAIN,Module.EMPTY};
            if(extra==Module.EMPTY)return armor;
            Module[] extended=Arrays.copyOf(armor,armor.length+1);
            extended[armor.length]=extra;
            return extended;
        }
        Module[] load(CompoundTag root,Face face) {
            int[] ids=root.getIntArray(name()+"_"+face.name());
            Module[] state=new Module[surface(face).cells()];
            for(int i=0;i<state.length;i++){
                Module[] opts=options(face,i);
                int id=ids.length==state.length?ids[i]:-1;
                state[i]=Arrays.stream(opts).filter(m->m.ordinal()==id).findFirst().orElse(
                    this==TORSO && face==Face.FRONT && i==0?Module.CORE:opts[0]);
            }
            return state;
        }
        void save(CompoundTag root,Face face,Module[] state){
            root.putIntArray(name()+"_"+face.name(),Arrays.stream(state).mapToInt(Enum::ordinal).toArray());
        }
    }
    record Surface(int width,int height){
        static final int PIXELS=4;
        int columns(){return (width+PIXELS-1)/PIXELS;}
        int rows(){return (height+PIXELS-1)/PIXELS;}
        int cells(){return columns()*rows();}
    }
    enum Module {
        EMPTY("空格"), ANDESITE("安山模块壳"), BRASS("黄铜模块壳"), COPPER("铜模块壳"), TRAIN("列车模块壳"),
        CORE("机载动力核心"), SENSOR("感应器模块"), TOOL("工具接口"), SHOULDER("肩部扩展支架"),
        BACK("背部挂架"), WALK("步行模块"), WHEEL("车轮模块"), EYE("眼睛模块"), MOUTH("嘴部模块");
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
                case EYE -> Items.ENDER_EYE;
                case MOUTH -> Items.REDSTONE;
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
        var root=Commands.literal("robotgrid").requires(s->s.hasPermission(2))
            .executes(c->open(c.getSource().getPlayerOrException(),Part.TORSO,Face.FRONT));
        for(Part p:Part.values()){
            var part=Commands.literal(p.name().toLowerCase(Locale.ROOT))
                .executes(c->open(c.getSource().getPlayerOrException(),p,Face.FRONT));
            for(Face f:Face.values()) part.then(Commands.literal(f.name().toLowerCase(Locale.ROOT))
                .executes(c->open(c.getSource().getPlayerOrException(),p,f)));
            root.then(part);
        }
        e.getDispatcher().register(root);
    }
    private static int open(ServerPlayer p,Part part,Face face){
        Surface size=part.surface(face);
        p.openMenu(new SimpleMenuProvider((id,inv,player)->new Editor(id,inv,part,face),
            Component.literal(part.title+" · "+face.label+" · "+size.columns()+"×"+size.rows())));
        return 1;
    }
    static final class Editor extends ChestMenu {
        final Part part;
        final Face face;
        final Surface size;
        final Module[] state;
        final SimpleContainer icons;
        Editor(int id,Inventory inv,Part part,Face face){
            this(id,inv,part,face,part.surface(face),new SimpleContainer(36));
        }
        private Editor(int id,Inventory inv,Part part,Face face,Surface size,SimpleContainer icons){
            super(MenuType.GENERIC_9x4,id,inv,icons,4);
            this.part=part;this.face=face;this.size=size;this.icons=icons;
            this.state=part.load(data(inv.player),face);
            for(Face f:Face.values()){
                ItemStack nav=new ItemStack(f==face?Items.LIME_STAINED_GLASS_PANE:Items.COMPASS);
                nav.set(DataComponents.CUSTOM_NAME,Component.literal(f.label));
                icons.setItem(27+f.ordinal(),nav);
            }
            for(int i=0;i<state.length;i++)draw(i);
        }
        private void draw(int i){icons.setItem((i/size.columns())*9+i%size.columns(),state[i].icon());}
        @Override public void clicked(int slot,int button,ClickType click,Player p){
            if(!(p instanceof ServerPlayer sp)|| !p.hasPermissions(2) || click!=ClickType.PICKUP)return;
            if(slot>=27 && slot<27+Face.values().length){
                Face target=Face.values()[slot-27];
                if(target!=face)sp.server.execute(()->{
                    if(sp.containerMenu==this)open(sp,part,target);
                });
                return;
            }
            if(slot<0 || slot>=9*size.rows() || slot%9>=size.columns())return;
            int i=(slot/9)*size.columns()+slot%9;
            Module[] opts=part.options(face,i);
            int index=Arrays.asList(opts).indexOf(state[i]);
            state[i]=opts[Math.floorMod(index+(button==1?-1:1),opts.length)];
            CompoundTag root=data(p);
            part.save(root,face,state);
            p.getPersistentData().put(KEY,root);
            draw(i);
            broadcastChanges();
        }
        @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
    }
    public static void main(String[] args) {
        int count=0;
        for(Part p:Part.values()){
            CompoundTag root=new CompoundTag();
            for(Face f:Face.values()){
                Surface surface=p.surface(f);
                Module[] initial=p.load(root,f);
                require(initial.length==surface.cells());
                require(Arrays.asList(p.options(f,0)).contains(Module.ANDESITE));
                for(int i=0;i<initial.length;i++)initial[i]=p.options(f,i)[p.options(f,i).length-1];
                p.save(root,f,initial);
                require(Arrays.equals(initial,p.load(root,f)));
                count+=initial.length;
            }
            require(root.getAllKeys().size()==6);
        }
        for(Face f:Face.values())require(Part.HEAD.surface(f).cells()==4);
        require(Part.TORSO.surface(Face.FRONT).cells()==6);
        require(Part.LEFT_LEG.surface(Face.BOTTOM).cells()==1);
        require(Part.TORSO.load(new CompoundTag(),Face.FRONT)[0]==Module.CORE);
        require(count==102);
        System.out.println("RobotGrid: 6 body parts, 36 surfaces, 102 independent cells, per-face storage: PASS");
    }
    private static void require(boolean check){if(!check)throw new AssertionError();}
}
