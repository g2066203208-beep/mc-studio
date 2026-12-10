package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.station.*;
import com.pockyl.diegesis.api.state.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** Delegate to native serving/storage methods; no duplicate inventory. */
final class ServingStations {
    private static final StationSchema PLAIN=StationSchema.builder().build();
    private static final StationSchema GLASS=StationSchema.builder().tank("cocktail_liquid",TankSpec.of(100)).control("pour_serial",ControlSpec.stepped(0,100000,100000,0).locked()).build();
    private static final StationSchema CUP=StationSchema.builder().control("pour_serial",ControlSpec.stepped(0,100000,100000,0).locked()).build();
    private static boolean inherits(Class<?> c,String name){
        for(;c!=null;c=c.getSuperclass())if(c.getSimpleName().equals(name)&&c.getName().startsWith("com.github.ysbbbbbb.kaleidoscope"))return true;
        return false;
    }
    private static boolean teaCup(Block b){return inherits(b.getClass(),"EmptyCupBlock")||inherits(b.getClass(),"TeacupBlock");}
    private static boolean matches(Block b,String name){
        String id=BuiltInRegistries.BLOCK.getKey(b).toString();
        return name.equals("cocktail_glass")?inherits(b.getClass(),"GlasswareBlock"):name.equals("teacup")?teaCup(b):name.equals("bar_cabinet")?
            (id.equals("kaleidoscope_tavern:bar_cabinet")||id.equals("kaleidoscope_tavern:glass_bar_cabinet")):id.equals("kaleidoscope_tavern:"+name);
    }
    static void register(){
        for(String name:List.of("teacup","cocktail_glass","glassware_holder","tilted_rack","circular_rack","holder","bar_cabinet")){
            var builder=Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,name.equals("teacup")?"cookery_teacup":"tavern_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->matches(b,name)).toList())
                .orientation(name.equals("glassware_holder")?StationType.Orientation.FIXED:StationType.Orientation.BLOCK)
                .schema(name.equals("cocktail_glass")?GLASS:name.equals("teacup")?CUP:PLAIN)
                .openWhen((p,pos,state)->!p.isShiftKeyDown()&&p.getMainHandItem().isEmpty())
                .logic(c->new Logic(name)).leaveWhenHurt();
            if(name.equals("cocktail_glass"))builder.hidesBlock();
            builder.register();
        }
    }
    private static int count(BlockState s,String name){
        for(var property:s.getProperties())if(property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty i&&i.getName().equals(name))return s.getValue(i);
        return 0;
    }
    private static Vec3 hit(String name,int slot,Direction f){
        if(name.equals("glassware_holder"))return new Vec3(slot%2==0?.25:.75,.75,slot/2==0?.25:.75);
        double x=.5,z=.5,y=.5;
        if(name.equals("tilted_rack")){x=(slot+.5)/3;z=.25;}
        if(name.equals("circular_rack")){
            double a=Math.toRadians(270-60*slot);x=.5+.31*Math.cos(a);z=.5+.31*Math.sin(a);y=.12;
        }
        if(name.equals("bar_cabinet")){x=slot==0?.25:.75;z=.25;}
        if(name.equals("teacup"))y=.13;
        // Inverse of AbstractStorageBlock#getLocalX/getLocalZ.
        return switch(f){
            case NORTH->new Vec3(1-x,y,z);
            case SOUTH->new Vec3(x,y,1-z);
            case EAST->new Vec3(1-z,y,1-x);
            case WEST->new Vec3(z,y,x);
            default->new Vec3(x,y,z);
        };
    }
    private static final class Logic implements StationLogic{
        private final String name;private long last=-1000;private int serial;
        Logic(String name){this.name=name;}
        @Override public void onCustomAction(StationContext c,Player p,String action,CompoundTag data){
            if(c.isClientSide()||!c.users().contains(p)||!p.getMainHandItem().isEmpty()||!action.startsWith("slot_")||c.level().getGameTime()-last<4)return;
            int slot;try{slot=Integer.parseInt(action.substring(5));}catch(NumberFormatException e){return;}
            int slots=switch(name){case "glassware_holder"->4;case "tilted_rack"->3;case "circular_rack"->6;case "bar_cabinet"->2;default->1;};
            if(slot<0||slot>=slots)return;
            var level=c.level();var pos=c.pos();var state=level.getBlockState(pos);
            if(!matches(state.getBlock(),name))return;
            ItemStack carried=p.inventoryMenu.getCarried();
            boolean pour=name.equals("teacup")&&BuiltInRegistries.ITEM.getKey(carried.getItem()).toString().equals("kaleidoscope_cookery:teapot");
            if(name.equals("teacup")&&!carried.isEmpty()&&!pour&&!inherits(carried.getItem().getClass(),"TeacupItem")
                &&!BuiltInRegistries.ITEM.getKey(carried.getItem()).toString().equals("kaleidoscope_cookery:empty_cup"))return;
            if(name.equals("cocktail_glass")){
                // Use the real ShakerItem useOn only for a filled shaker on an empty glass.
                boolean empty=BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("kaleidoscope_tavern:empty_glassware");
                if(!carried.isEmpty()&&(!empty||!BuiltInRegistries.ITEM.getKey(carried.getItem()).toString().equals("kaleidoscope_tavern:shaker")))return;
                try{
                    if(!carried.isEmpty()){
                        var has=carried.getItem().getClass().getDeclaredMethod("hasResult",ItemStack.class);
                        if(!has.trySetAccessible()||!Boolean.TRUE.equals(has.invoke(null,carried)))return;
                    }
                    p.inventoryMenu.setCarried(ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,carried);
                    try{
                        var f=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
                        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
                        if(!carried.isEmpty()){
                            carried.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                            if(level.getBlockState(pos).getBlock()!=state.getBlock()){
                                c.state().setControl("pour_serial",++serial%100001);
                                last=level.getGameTime()+24;
                            }
                        }else{
                            // GlasswareBlock's method is protected. Locate the actual inherited implementation.
                            java.lang.reflect.Method m=null;
                            for(Class<?> k=state.getBlock().getClass();k!=null&&m==null;k=k.getSuperclass()){
                                try{m=k.getDeclaredMethod("useItemOn",ItemStack.class,BlockState.class,Level.class,BlockPos.class,Player.class,InteractionHand.class,BlockHitResult.class);}
                                catch(NoSuchMethodException ignored){}
                            }
                            if(m!=null&&m.trySetAccessible())m.invoke(state.getBlock(),carried,state,level,pos,p,InteractionHand.MAIN_HAND,hit);
                        }
                    }finally{
                        var rest=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.setCarried(rest);p.getInventory().setChanged();
                    }
                }catch(ReflectiveOperationException ex){org.slf4j.LoggerFactory.getLogger("MCStudio/Serving").error("Native cocktail pour failed",ex);}
                return;
            }
            try{
                var method=state.getBlock().getClass().getMethod("useItemOn",ItemStack.class,BlockState.class,Level.class,BlockPos.class,Player.class,InteractionHand.class,BlockHitResult.class);
                last=level.getGameTime();
                p.inventoryMenu.setCarried(ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,carried);
                try{
                    var facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
                    method.invoke(state.getBlock(),carried,state,level,pos,p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atLowerCornerOf(pos).add(hit(name,slot,facing)),facing,pos,false));
                    if(pour&&count(level.getBlockState(pos),"tea_count")>count(state,"tea_count")){
                        c.state().setControl("pour_serial",++serial%100001);
                        last=level.getGameTime()+18;
                    }
                }finally{
                    var rest=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    p.inventoryMenu.setCarried(rest);p.getInventory().setChanged();
                }
            }catch(ReflectiveOperationException e){org.slf4j.LoggerFactory.getLogger("MCStudio/Serving").error("Native serving action failed",e);}
        }
    }
    private ServingStations(){}
}
