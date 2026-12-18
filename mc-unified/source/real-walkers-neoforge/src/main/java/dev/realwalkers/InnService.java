package dev.realwalkers;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.network.Filterable;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dev.realwalkers.worldgen.CityFirstGenerator;
import com.mojang.brigadier.arguments.IntegerArgumentType;

@EventBusSubscriber(modid="realwalkers")
public final class InnService extends SavedData {
    private static final String COOK="GodoneInnCook";
    private static final Factory<InnService> STORE=new Factory<>(InnService::new,InnService::load,null);
    private record Dish(String label,Item raw,Item meal){}
    private static final List<Dish> MENU=List.of(new Dish("炭烤土豆",Items.POTATO,Items.BAKED_POTATO),
        new Dish("烤鳕鱼",Items.COD,Items.COOKED_COD));
    record Ticket(int id,int table,int dish,UUID customer){}
    static final class Kitchen {
        boolean stocked;
        int active;
        long retry;
        Integer printed;
        final List<Ticket> queue=new ArrayList<>();
    }
    final Map<String,Kitchen> kitchens=new HashMap<>();
    int next=1;
    private static InnService bank(ServerLevel l){return l.getDataStorage().computeIfAbsent(STORE,"godone_inn_service");}
    static boolean owns(Walker w){return w.getPersistentData().contains(COOK);}
    static CityFirstGenerator.InnSite site(ServerLevel l,String town){
        return l.getChunkSource().getGenerator() instanceof CityFirstGenerator g?g.innSite(l.getSeed(),town).orElse(null):null;
    }
    static boolean queue(ServerLevel l,String town,CityFirstGenerator.InnSite inn,CityFirstGenerator.InnTable t,int recipe,UUID customer){
        if(recipe<0||recipe>=MENU.size()||!(l.getBlockEntity(t.tray()) instanceof BarrelBlockEntity tray)
           ||!(l.getBlockEntity(inn.pantry()) instanceof BarrelBlockEntity pantry)
           ||!(l.getBlockEntity(inn.oven()) instanceof FurnaceBlockEntity oven))return false;
        var data=bank(l);var kitchen=data.kitchens.computeIfAbsent(town,ignored->new Kitchen());
        if(kitchen.queue.size()>=24||kitchen.queue.stream().anyMatch(row->row.customer.equals(customer)&&row.table==t.number()))return false;
        var empty=0;
        for(int i=0;i<tray.getContainerSize();i++)if(tray.getItem(i).isEmpty())empty++;
        if(kitchen.queue.stream().filter(row->row.table==t.number()).count()>=empty)return false;
        if(!canQueue(pantry,oven.getItem(1),kitchen,recipe))return false;
        kitchen.queue.add(new Ticket(data.next++,t.number(),recipe,customer));data.setDirty();
        return true;
    }
    /** Pending tickets reserve against actual inventory; the active ticket was already debited. */
    static boolean canQueue(net.minecraft.world.Container pantry,ItemStack ovenFuel,Kitchen k,int recipe){
        if(recipe<0||recipe>=MENU.size())return false;
        int[] required=new int[MENU.size()];required[recipe]++;
        for(var row:k.queue)if(row.id!=k.active)required[row.dish]++;
        int[] available=new int[MENU.size()];
        for(int i=0;i<required.length;i++)available[i]=count(pantry,MENU.get(i).raw);
        int fuel=count(pantry,Items.COAL)+count(pantry,Items.CHARCOAL);
        if(k.active==0&&(ovenFuel.is(Items.COAL)||ovenFuel.is(Items.CHARCOAL)))fuel+=ovenFuel.getCount();
        return InnDemand.fits(available,required,fuel);
    }
    private static int count(net.minecraft.world.Container storage,Item item){
        int n=0;
        for(int i=0;i<storage.getContainerSize();i++)if(storage.getItem(i).is(item))n+=storage.getItem(i).getCount();
        return n;
    }
    static boolean tableVacant(ServerLevel l,String town,CityFirstGenerator.InnTable t){
        var k=bank(l).kitchens.get(town);
        if(k!=null&&k.queue.stream().anyMatch(ticket->ticket.table==t.number()))return false;
        return l.getBlockEntity(t.tray()) instanceof BarrelBlockEntity b&&b.isEmpty();
    }
    static void removeWaiting(ServerLevel l,String town,UUID customer){
        var bank=bank(l);var k=bank.kitchens.get(town);
        if(k!=null&&k.queue.removeIf(t->t.id!=k.active&&t.customer.equals(customer)))bank.setDirty();
    }
    @SubscribeEvent public static void command(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_order").then(Commands.argument("menu",BlockPosArgument.blockPos())
            .then(Commands.argument("dish",IntegerArgumentType.integer(0,MENU.size()-1)).executes(c->{
                var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var pos=BlockPosArgument.getLoadedBlockPos(c,"menu");
                if(p.isSpectator()||!pos.closerToCenterThan(p.position(),5)||!l.getBlockState(pos).is(Blocks.LECTERN))return 0;
                var town=WantedWarrants.location(l,pos);var inn=site(l,town);
                if(inn==null)return 0;
                for(var t:inn.tables())if(t.menu().equals(pos)){
                    boolean ok=queue(l,town,inn,t,IntegerArgumentType.getInteger(c,"dish"),p.getUUID());
                    p.displayClientMessage(Component.literal(ok?"第 "+t.number()+" 桌已下单。":"暂不能下单：本桌有待处理订单、餐柜已满，或食材与燃料不足。"),true);
                    return ok?1:0;
                }
                return 0;
            }))));
    }
    @SubscribeEvent public static void interact(PlayerInteractEvent.RightClickBlock e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||e.getHand()!=InteractionHand.MAIN_HAND)return;
        var pos=e.getPos();var l=p.serverLevel();
        if(!(l.getBlockEntity(pos) instanceof LecternBlockEntity lectern))return;
        var town=WantedWarrants.location(l,pos);var inn=site(l,town);
        if(inn==null)return;
        for(var t:inn.tables())if(t.menu().equals(pos)){
            menuBook(l,inn,t,lectern);p.openMenu(lectern);e.setCanceled(true);return;
        }
        if(inn.orders().equals(pos)){
            kitchenBook(l,inn,bank(l).kitchens.get(town),lectern);p.openMenu(lectern);e.setCanceled(true);
        }else if(inn.frontDesk().equals(pos)){
            book(l,pos,lectern,"旅店接待",List.of(Component.literal("旅店接待\n\n楼下饭堂，楼上四间客房。门前进店，马车请到侧巷与后院。")));
            p.openMenu(lectern);e.setCanceled(true);
        }
    }
    private static void menuBook(ServerLevel l,CityFirstGenerator.InnSite inn,CityFirstGenerator.InnTable t,LecternBlockEntity lectern){
        var pos=t.menu();
        var k=bank(l).kitchens.get(WantedWarrants.location(l,pos));
        if(k==null)k=new Kitchen();
        var pantry=l.getBlockEntity(inn.pantry());
        var oven=l.getBlockEntity(inn.oven());
        MutableComponent page=Component.literal("今日菜单\n第 "+t.number()+" 桌\n\n").withStyle(ChatFormatting.DARK_RED);
        for(int i=0;i<MENU.size();i++){
            String cmd="/godone_order "+pos.getX()+" "+pos.getY()+" "+pos.getZ()+" "+i;
            boolean available=pantry instanceof BarrelBlockEntity b&&oven instanceof FurnaceBlockEntity f&&canQueue(b,f.getItem(1),k,i);
            if(available)page.append(Component.literal(MENU.get(i).label+"  [点餐]\n").withStyle(s->s.withColor(ChatFormatting.DARK_GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,cmd))));
            else page.append(Component.literal(MENU.get(i).label+"  [暂缺]\n").withStyle(ChatFormatting.DARK_GRAY));
        }
        page.append(Component.literal("\n按落单顺序制作。\n出餐后到本桌餐柜取用。").withStyle(ChatFormatting.DARK_GRAY));
        book(l,pos,lectern,"第 "+t.number()+" 桌 · 菜单",List.of(page));
    }
    private static void kitchenBook(ServerLevel l,CityFirstGenerator.InnSite inn,Kitchen k,LecternBlockEntity lectern){
            List<Component> pages=new ArrayList<>();
            MutableComponent page=Component.literal("后厨 · 出餐顺序\n\n");
            if(k==null||k.queue.isEmpty())page.append("当前没有订单。");
            else for(int i=0;i<k.queue.size();i++){
                var t=k.queue.get(i);
                if(i>0&&i%7==0){pages.add(page);page=Component.literal("后厨 · 续\n\n");}
                page.append(Component.literal("#"+t.id+"  "+t.table+"桌\n"+MENU.get(t.dish).label+
                    (k.active==t.id?" · 制作中\n":" · 等候\n")));
            }
            pages.add(page);
            book(l,inn.orders(),lectern,"后厨订单",pages);
            if(k!=null)k.printed=Objects.hash(k.active,k.queue);
    }
    private static void book(ServerLevel l,BlockPos pos,LecternBlockEntity lectern,String name,List<Component> pages){
        var item=new ItemStack(Items.WRITTEN_BOOK);
        item.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough(name),"旅店",0,
            pages.stream().map(Filterable::passThrough).toList(),true));
        lectern.setBook(item);LecternBlock.resetBookState(null,l,pos,l.getBlockState(pos),true);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%12!=0)return;
        var l=e.getServer().overworld();Set<String> active=new HashSet<>();
        for(var p:l.players()){
            var town=WantedWarrants.location(l,p.blockPosition());
            if(town.isEmpty()||!active.add(town))continue;
            var inn=site(l,town);
            if(inn==null||!inn.oven().closerToCenterThan(p.position(),112))continue;
            advance(l,town,inn);
        }
    }
    static void advance(ServerLevel l,String town,CityFirstGenerator.InnSite inn){
        if(!CityPatrols.loaded(l,inn.kitchen())||!CityPatrols.walkable(l,inn.kitchen())||
           !(l.getBlockEntity(inn.pantry()) instanceof BarrelBlockEntity pantry)||
           !(l.getBlockEntity(inn.oven()) instanceof FurnaceBlockEntity oven))return;
        var data=bank(l);var k=data.kitchens.computeIfAbsent(town,ignored->new Kitchen());
        for(var table:inn.tables())if(l.getBlockEntity(table.menu()) instanceof LecternBlockEntity menu&&menu.getBook().isEmpty())
            menuBook(l,inn,table,menu);
        if(l.getBlockEntity(inn.orders()) instanceof LecternBlockEntity list&&
           (list.getBook().isEmpty()||!Objects.equals(k.printed,Objects.hash(k.active,k.queue))))
            kitchenBook(l,inn,k,list);
        var uid=UUID.nameUUIDFromBytes(("godone/inn/cook/"+l.getSeed()+"/"+town).getBytes(StandardCharsets.UTF_8));
        Walker cook=l.getEntity(uid) instanceof Walker w?w:null;
        if(cook==null&&!k.stocked){
            cook=Walkers.TYPE.get().create(l);
            if(cook==null)return;
            var at=Vec3.atBottomCenterOf(inn.kitchen());
            cook.setUUID(uid);cook.setPersistenceRequired();cook.moveTo(at.x,at.y,at.z,0,0);
            cook.assignSocial(town,"reserved");cook.getPersistentData().putString(COOK,town);
            cook.setCustomName(Component.literal("旅店厨师"));
            if(!l.noCollision(cook,cook.getBoundingBox())||!l.addFreshEntity(cook))return;
            pantry.setItem(0,new ItemStack(Items.POTATO,12));pantry.setItem(1,new ItemStack(Items.COD,8));
            pantry.setItem(2,new ItemStack(Items.COAL,6));pantry.setChanged();k.stocked=true;data.setDirty();
        }
        if(cook==null||k.queue.isEmpty()||k.retry>l.getGameTime()||cook.isPassenger()||!cook.isAlive())return;
        var head=k.queue.getFirst();var dish=MENU.get(head.dish);
        var t=inn.tables().get(head.table-1);
        if(!(l.getBlockEntity(t.tray()) instanceof BarrelBlockEntity tray))return;
        k.retry=l.getGameTime()+24;
        if(k.active==head.id&&cook.getMainHandItem().is(dish.meal)){
            if(!cook.reached(t.standing())){CivicCell.route(l,town,cook,t.standing(),.86);return;}
            for(int i=0;i<tray.getContainerSize();i++)if(tray.getItem(i).isEmpty()){
                tray.setItem(i,cook.getMainHandItem().copy());tray.setChanged();cook.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                cook.swing(InteractionHand.MAIN_HAND);k.queue.removeFirst();k.active=0;data.setDirty();
                System.out.println("GODONE_INN_SERVED ticket="+head.id+" table="+head.table+" dish="+head.dish);
                return;
            }
            return;
        }
        if(!cook.reached(inn.kitchen())){CivicCell.route(l,town,cook,inn.kitchen(),.83);return;}
        if(k.active==head.id&&oven.getItem(2).is(dish.meal)&&cook.getMainHandItem().isEmpty()){
            cook.setItemInHand(InteractionHand.MAIN_HAND,oven.removeItem(2,1));oven.setChanged();return;
        }
        if(k.active!=0||!oven.getItem(0).isEmpty()||!oven.getItem(2).isEmpty()||!cook.getMainHandItem().isEmpty())return;
        int raw=find(pantry,dish.raw),fuel=find(pantry,Items.CHARCOAL);
        if(fuel<0)fuel=find(pantry,Items.COAL);
        if(raw<0||oven.getItem(1).isEmpty()&&fuel<0)return;
        oven.setItem(0,pantry.removeItem(raw,1));
        if(oven.getItem(1).isEmpty())oven.setItem(1,pantry.removeItem(fuel,1));
        oven.setChanged();pantry.setChanged();cook.swing(InteractionHand.MAIN_HAND);k.active=head.id;data.setDirty();
        System.out.println("GODONE_INN_COOKING ticket="+head.id+" table="+head.table+" dish="+head.dish);
    }
    private static int find(BarrelBlockEntity b,Item wanted){
        for(int i=0;i<b.getContainerSize();i++)if(b.getItem(i).is(wanted))return i;
        return -1;
    }
    private static InnService load(CompoundTag tag,HolderLookup.Provider ignored){
        var data=new InnService();data.next=Math.max(1,tag.getInt("Next"));
        for(var n:tag.getList("Kitchens",Tag.TAG_COMPOUND)){
            var a=(CompoundTag)n;var k=new Kitchen();k.stocked=a.getBoolean("Stocked");k.active=a.getInt("Active");
            for(var t:a.getList("Tickets",Tag.TAG_COMPOUND)){
                var b=(CompoundTag)t;int table=b.getInt("Table"),dish=b.getInt("Dish");
                if(table>=1&&table<=9&&dish>=0&&dish<MENU.size()&&b.hasUUID("Customer"))
                    k.queue.add(new Ticket(b.getInt("Id"),table,dish,b.getUUID("Customer")));
            }
            data.kitchens.put(a.getString("Town"),k);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider ignored){
        tag.putInt("Next",next);var rows=new ListTag();
        kitchens.forEach((town,k)->{
            var a=new CompoundTag();a.putString("Town",town);a.putBoolean("Stocked",k.stocked);a.putInt("Active",k.active);
            var ts=new ListTag();for(var t:k.queue){
                var b=new CompoundTag();b.putInt("Id",t.id);b.putInt("Table",t.table);b.putInt("Dish",t.dish);b.putUUID("Customer",t.customer);ts.add(b);
            }
            a.put("Tickets",ts);rows.add(a);
        });
        tag.put("Kitchens",rows);return tag;
    }
}
