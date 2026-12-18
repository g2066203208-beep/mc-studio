package dev.realwalkers;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dev.realwalkers.worldgen.CityFirstGenerator;

/** Small physical potato supply line. Carries stock in the actual actor's hand; never forces chunks. */
@EventBusSubscriber(modid="realwalkers")
public final class CityFoodWorkers extends SavedData {
    private static final String NAME="GodoneFoodWorker";
    private static final String PHASE="FoodPhase",INDEX="FoodIndex",COOLDOWN="FoodRetry";
    private static final Factory<CityFoodWorkers> DATA=new Factory<>(CityFoodWorkers::new,CityFoodWorkers::load,null);
    private final Set<String> issued=new HashSet<>();
    private final Map<String,CityFirstGenerator.FoodRoute> routes=new HashMap<>();
    static boolean owns(Walker w){return w.getPersistentData().contains(NAME);}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%8!=0)return;
        var l=e.getServer().overworld();
        if(!(l.getChunkSource().getGenerator() instanceof CityFirstGenerator gen))return;
        var db=l.getDataStorage().computeIfAbsent(DATA,"godone_food_workers");
        var visited=new HashSet<String>();
        for(var viewer:l.players()){
            String town=WantedWarrants.location(l,viewer.blockPosition());
            if(town.isEmpty()||!visited.add(town))continue;
            var ag=gen.agriculture(l.getSeed(),town).orElse(null);
            var inn=gen.innSite(l.getSeed(),town).orElse(null);
            if(ag==null||inn==null)continue;
            var route=db.routes.get(town);
            if(route==null){
                route=gen.foodRoute(l.getSeed(),town).orElse(null);
                if(route==null)continue;
                db.routes.put(town,route);
            }
            var grower=worker(l,db,town,route.farmEntry(),false);
            if(grower!=null)farm(l,town,grower,ag.granary(),route);
            var loader=route.loading().offset(1,0,0);
            var carrier=worker(l,db,town,loader,true);
            if(carrier!=null)deliver(l,town,carrier,ag.granary(),inn.pantry(),route);
        }
    }
    private static Walker worker(ServerLevel l,CityFoodWorkers db,String town,BlockPos at,boolean courier){
        String key=town+(courier?"/porter":"/grower");
        var id=UUID.nameUUIDFromBytes(("godone/food/"+l.getSeed()+"/"+key).getBytes(StandardCharsets.UTF_8));
        if(l.getEntity(id) instanceof Walker w)return w;
        if(db.issued.contains(key)||!CityPatrols.walkable(l,at))return null;
        var actor=Walkers.TYPE.get().create(l);
        if(actor==null)return null;
        var feet=Vec3.atBottomCenterOf(at);
        actor.moveTo(feet.x,feet.y,feet.z,0,0);
        actor.assignSocial(town,"reserved");actor.setUUID(id);
        actor.getPersistentData().putString(NAME,key);
        actor.setCustomName(net.minecraft.network.chat.Component.literal(courier?"粮仓运粮伙计":"农场农夫"));
        if(!l.noCollision(actor,actor.getBoundingBox())||!l.addFreshEntity(actor))return null;
        db.issued.add(key);db.setDirty();return actor;
    }
    private static void farm(ServerLevel l,String town,Walker w,BlockPos granary,CityFirstGenerator.FoodRoute r){
        if(!ready(l,w))return;
        var n=w.getPersistentData();int phase=n.getInt(PHASE);
        if(phase==0){
            if(!w.getMainHandItem().isEmpty()&&w.getMainHandItem().getCount()>=6){phase(w,1);return;}
            for(var crop:r.cropTargets()){
                if(!l.hasChunkAt(crop))continue;
                var s=l.getBlockState(crop);
                if(!s.is(Blocks.POTATOES)||!((CropBlock)Blocks.POTATOES).isMaxAge(s))continue;
                var stand=standNear(l,crop);
                if(stand==null)continue;
                if(!close(w,stand)){walk(l,town,w,stand);return;}
                var existing=w.getMainHandItem();
                if(!existing.isEmpty()&&!existing.is(Items.POTATO))return;
                int total=Block.getDrops(s,l,crop,null,w,ItemStack.EMPTY).stream()
                    .filter(stack->stack.is(Items.POTATO)).mapToInt(ItemStack::getCount).sum();
                if(total<=1)continue;
                int kept=total-1;
                if(existing.getCount()+kept>64)return;
                if(!l.setBlock(crop,s.setValue(CropBlock.AGE,0),Block.UPDATE_ALL))return;
                w.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.POTATO,existing.getCount()+kept));
                w.swing(InteractionHand.MAIN_HAND);
                System.out.println("GODONE_POTATO_HARVEST crop="+crop+" gross="+total+" replant=1 held="+w.getMainHandItem().getCount());
                if(w.getMainHandItem().getCount()>=6)phase(w,1);
                return;
            }
            if(!w.getMainHandItem().isEmpty())phase(w,1);
        }else if(phase==1){
            if(follow(l,town,w,r.fieldWaypoints().reversed()))phase(w,2);
        }else if(phase==2){
            if(!close(w,r.loading())){walk(l,town,w,r.loading());return;}
            if(l.getBlockEntity(granary) instanceof BarrelBlockEntity b&&w.getMainHandItem().is(Items.POTATO)){
                int moved=deposit(b,w);
                if(moved>0)System.out.println("GODONE_POTATO_GRANARY in="+moved+" total="+count(b));
            }
            if(w.getMainHandItem().isEmpty())phase(w,3);
        }else if(follow(l,town,w,r.fieldWaypoints()))phase(w,0);
    }
    private static void deliver(ServerLevel l,String town,Walker w,BlockPos granary,BlockPos pantry,CityFirstGenerator.FoodRoute r){
        if(!ready(l,w))return;
        var n=w.getPersistentData();int phase=n.getInt(PHASE);
        if(phase==0){
            if(!w.getMainHandItem().isEmpty()){phase(w,1);return;}
            var station=r.loading().offset(1,0,0);
            if(!close(w,station)){walk(l,town,w,station);return;}
            if(!(l.getBlockEntity(granary) instanceof BarrelBlockEntity src))return;
            for(int i=0;i<src.getContainerSize();i++)if(src.getItem(i).is(Items.POTATO)){
                var take=src.removeItem(i,Math.min(12,src.getItem(i).getCount()));
                if(take.isEmpty())return;
                src.setChanged();w.setItemInHand(InteractionHand.MAIN_HAND,take);
                System.out.println("GODONE_POTATO_COURIER out="+take.getCount()+" total="+count(src));
                phase(w,1);return;
            }
        }else if(phase==1){
            if(follow(l,town,w,r.innWaypoints()))phase(w,2);
        }else if(phase==2){
            if(!(l.getBlockEntity(pantry) instanceof BarrelBlockEntity dst)||!pantry.closerToCenterThan(w.position(),3))return;
            if(w.getMainHandItem().is(Items.POTATO)){
                int moved=deposit(dst,w);
                if(moved>0)System.out.println("GODONE_POTATO_INN delivered="+moved+" pantry="+count(dst));
            }
            if(w.getMainHandItem().isEmpty())phase(w,3);
        }else if(follow(l,town,w,r.innWaypoints().reversed()))phase(w,0);
    }
    private static boolean ready(ServerLevel l,Walker w){
        if(!w.isAlive()||w.isPassenger()||w.isSleeping()||w.isLawfullyRestrained()||!CityPatrols.loaded(l,w.blockPosition()))return false;
        return true;
    }
    private static BlockPos standNear(ServerLevel l,BlockPos crop){
        for(var face:Direction.Plane.HORIZONTAL){
            var p=crop.relative(face);
            if(CityPatrols.walkable(l,p)&&l.getBlockState(p).isAir())return p;
        }
        return null;
    }
    private static int count(BarrelBlockEntity b){
        int n=0;
        for(int i=0;i<b.getContainerSize();i++)if(b.getItem(i).is(Items.POTATO))n+=b.getItem(i).getCount();
        return n;
    }
    private static int deposit(BarrelBlockEntity b,Walker w){
        var item=w.getMainHandItem();
        for(int i=0;i<b.getContainerSize();i++){
            var cur=b.getItem(i);
            if(!cur.isEmpty()&&!ItemStack.isSameItemSameComponents(cur,item))continue;
            int n=Math.min(item.getCount(),item.getMaxStackSize()-cur.getCount());
            if(n<=0)continue;
            b.setItem(i,item.copyWithCount(cur.getCount()+n));b.setChanged();
            w.setItemInHand(InteractionHand.MAIN_HAND,item.getCount()==n?ItemStack.EMPTY:item.copyWithCount(item.getCount()-n));
            w.swing(InteractionHand.MAIN_HAND);
            return n;
        }
        return 0;
    }
    private static boolean close(Walker w,BlockPos p){return p.closerToCenterThan(w.position(),1.65)&&Math.abs(p.getY()-w.getY())<1.2;}
    private static void phase(Walker w,int p){
        w.getPersistentData().putInt(PHASE,p);w.getPersistentData().putInt(INDEX,0);
        w.getNavigation().stop();
    }
    private static boolean follow(ServerLevel l,String town,Walker w,List<BlockPos> points){
        int i=w.getPersistentData().getInt(INDEX);
        if(i>=points.size())return true;
        var p=points.get(i);
        if(close(w,p)){w.getPersistentData().putInt(INDEX,i+1);return i+1>=points.size();}
        walk(l,town,w,p);return false;
    }
    private static void walk(ServerLevel l,String town,Walker w,BlockPos goal){
        var nav=w.getNavigation();var old=nav.getPath();
        if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
        if(old!=null&&!old.isDone()&&old.getNextEntityPos(w).distanceToSqr(w.position())<7){
            var p=old.getNextNodePos();var s=l.getBlockState(p);
            if(s.is(Blocks.SPRUCE_DOOR)&&s.getBlock() instanceof DoorBlock d)d.setOpen(w,l,s,p,true);
        }
        if(!nav.isDone()&&goal.equals(nav.getTargetPos()))return;
        var now=l.getGameTime();
        if(now<w.getPersistentData().getLong(COOLDOWN)||!CityPatrols.walkable(l,goal))return;
        w.getPersistentData().putLong(COOLDOWN,now+16);
        CivicCell.route(l,town,w,goal,.93);
    }
    private static CityFoodWorkers load(CompoundTag n,HolderLookup.Provider ignored){
        var d=new CityFoodWorkers();
        for(var x:n.getList("Workers",Tag.TAG_STRING))d.issued.add(x.getAsString());
        return d;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
        var rows=new ListTag();
        issued.stream().sorted().forEach(x->rows.add(StringTag.valueOf(x)));
        n.put("Workers",rows);return n;
    }
}
