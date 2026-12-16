package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.camp.NativeCampfirePlacement;
import dev.realwalkers.camp.NativeCampCooking;
import dev.realwalkers.camp.NightCampClock;
import dev.realwalkers.camp.CampRoles;
import dev.realwalkers.camp.CampRoles.Duty;
import dev.realwalkers.work.WorkerInventory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Camps for generated faction roads: actual travel, supplies, prayer, meals and poses. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionNightCamp {
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final Map<UUID,Camp> camps=new HashMap<>();
    private static final String EQUIPPED="GodoneFactionCampSupplies";
    private static final String LAST_DAY="GodoneFactionCampLastDay";
    private static final String SQUAD="GodoneRoadSquad";
    private static final class Camp {
        final ServerLevel level;final long day,began;
        final BlockPos fire;final Walker host,cook,quartermaster,server;final List<Walker> members;
        final List<Set<Duty>> duties;
        final Map<UUID,Long> lastDefense=new HashMap<>();
        final List<BlockPos> spots;final Map<Walker,ArmorStand> seats=new HashMap<>();
        final Set<Walker> prayer=new HashSet<>();
        final BlockPos pot;
        Display.TextDisplay bubble;
        Walker bubbleSpeaker;
        long prayerAt=-1, nextCook, nextLine,eatAt;
        int ingredients, lines, meals, served, sleeping;
        boolean fired,usesPot,brew,vanillaFuel,done,heldForClick;
        NativeSupperPot.Plan plan;
        long lastTick=-1;
        Camp(ServerLevel l,BlockPos fire,Walker host,List<Walker> members,List<BlockPos> spots){
            this.level=l;this.fire=fire;this.host=host;this.members=members;this.spots=spots;this.pot=fire.above();
            this.duties=CampRoles.assign(members.size());
            this.cook=holder(Duty.COOK);this.quartermaster=holder(Duty.SUPPLIES);this.server=holder(Duty.SERVE);
            began=l.getGameTime();day=NightCampClock.campDay(l.getDayTime());
        }
        Walker holder(Duty duty){
            for(int i=0;i<members.size();i++)if(duties.get(i).contains(duty))return members.get(i);
            throw new IllegalStateException("missing "+duty);
        }
    }
    private FactionNightCamp(){}
    public static void assignSquad(Walker w,String squad){
        if(squad!=null&&!squad.isBlank()&&squad.length()<=64&&w.getPersistentData().getString(SQUAD).isEmpty())
            w.getPersistentData().putString(SQUAD,squad);
    }
    static boolean ownsMotion(Walker w){return camps.containsKey(w.getUUID());}
    public record Witness(BlockPos fire,int group,int prayed,int meals,int seats,int exchanges,int asleep,boolean lit){}
    public static Witness witness(Walker host){
        var c=camps.get(host.getUUID());
        return c==null?null:new Witness(c.fire,c.members.size(),c.prayer.size(),c.meals,c.seats.size(),c.lines,c.sleeping,c.fired);
    }
    private static net.minecraft.world.SimpleContainer pack(Walker w){
        return ((WorkerInventory)(Object)w).realwalkersWorkInventory();
    }
    public static void equipTraveler(Walker w,String faction){
        var n=w.getPersistentData();if(n.getBoolean(EQUIPPED))return;
        n.putBoolean(EQUIPPED,true);
        if(w.social.faction.isEmpty())w.assignSocial(faction,"reserved");
        if(n.getString("GodoneDeity").isBlank())n.putString("GodoneDeity","godone:"+w.social.faction);
        keep(w,new ItemStack(Items.CAMPFIRE));
        if(NativeSupperPot.item()!=Items.AIR){
            keep(w,new ItemStack(NativeSupperPot.item()));
            for(var it:NativeSupperPot.RECIPE)keep(w,new ItemStack(it,2));
        }
        keep(w,new ItemStack(Items.POTATO,2));
    }
    private static void keep(Walker w,ItemStack item){
        var extra=pack(w).addItem(item);if(!extra.isEmpty())w.spawnAtLocation(extra);
    }
    private static boolean hold(Walker w, Item item){
        if(w.getMainHandItem().is(item))return true;
        if(!w.getMainHandItem().isEmpty()){keep(w,w.getMainHandItem().copy());w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);}
        var bag=pack(w);
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).is(item)){
            w.setItemInHand(InteractionHand.MAIN_HAND,bag.removeItem(i,1));return true;
        }
        return false;
    }
    private static void stow(Walker w){
        if(w.getMainHandItem().isEmpty())return;
        var stack=w.getMainHandItem().copy();w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);keep(w,stack);
    }
    public static boolean step(ServerLevel l,Walker w,List<BlockPos> road,int node){
        var current=camps.get(w.getUUID());if(current!=null){advance(current);return true;}
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);long day=NightCampClock.campDay(l.getDayTime());
        if(local<NightCampClock.DUSK||local>=15_200||w.isPassenger()||!w.isAlive()||!w.onGround()||
                !w.getPersistentData().getBoolean(EQUIPPED)||w.getPersistentData().getString("GodoneDeity").isBlank()
                ||(w.getPersistentData().contains(LAST_DAY)&&w.getPersistentData().getLong(LAST_DAY)==day)
                ||(!pack(w).hasAnyOf(Set.of(Items.CAMPFIRE))&&!w.getMainHandItem().is(Items.CAMPFIRE)))return false;
        var squad=w.getPersistentData().getString(SQUAD);
        var members=new ArrayList<Walker>();members.add(w);
        if(!squad.isBlank())l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(12,2,12),n->n!=w&&n.isAlive()&&n.onGround()&&!n.isPassenger()&&
            n.getPersistentData().getBoolean(EQUIPPED)&&!ownsMotion(n)&&
            squad.equals(n.getPersistentData().getString(SQUAD))&&
            (!n.getPersistentData().contains(LAST_DAY)||n.getPersistentData().getLong(LAST_DAY)!=day))
            .stream().sorted(Comparator.comparingDouble(w::distanceToSqr)).forEach(members::add);
        var anchor=road.get(Math.clamp(node,0,road.size()-1));
        int ring=Math.max(2,(int)Math.ceil(members.size()/4.0));
        for(int radius:new int[]{10,12,14,16})for(Direction side:Direction.Plane.HORIZONTAL){
            var site=anchor.relative(side,radius);
            var spots=seatsAround(site,side,members.size(),ring);
            if(spots.size()!=members.size()||!clear(l,site)||spots.stream().anyMatch(p->!clear(l,p))||!l.isEmptyBlock(site.above(2))
                    ||nearRoad(road,site)||spots.stream().anyMatch(p->nearRoad(road,p))
                    ||camps.values().stream().anyMatch(c->c.level==l&&c.fire.distSqr(site)<144))continue;
            var camp=new Camp(l,site,w,members,spots);
            for(var a:members){a.getPersistentData().putLong(LAST_DAY,day);a.getNavigation().stop();camps.put(a.getUUID(),camp);}
            LOG.info("GODONE_FACTION_NIGHT_SETUP fire={} group={} squad={} duties={}",site,members.size(),squad,camp.duties);
            advance(camp);return true;
        }
        return false;
    }
    private static List<BlockPos> seatsAround(BlockPos fire,Direction outward,int count,int radius){
        var spots=new ArrayList<BlockPos>();
        for(int i=0;i<count;i++){
            double a=2*Math.PI*i/count;
            int forward=(int)Math.round(radius*Math.cos(a)), sideways=(int)Math.round(radius*Math.sin(a));
            var seat=fire.relative(outward,forward).relative(outward.getClockWise(),sideways);
            if(spots.contains(seat))return List.of();
            spots.add(seat);
        }
        return List.copyOf(spots);
    }
    private static boolean nearRoad(List<BlockPos> road,BlockPos p){
        return road.stream().anyMatch(q->p.distSqr(q)<81);
    }
    private static boolean clear(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.getWorldBorder().isWithinBounds(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())
            &&l.getBlockState(p.below()).is(Blocks.GRASS_BLOCK);
    }
    private static void advance(Camp c){
        if(c.done)return;
        var l=c.level;long now=l.getGameTime();
        if(c.lastTick==now)return;c.lastTick=now;
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);
        if(c.day!=NightCampClock.campDay(l.getDayTime())||local<NightCampClock.DUSK||
                c.members.stream().anyMatch(w->!w.isAlive()||w.isRemoved()||w.level()!=l)){end(c);return;}
        if(defend(c,now))return;
        boolean ready=true;
        for(int i=0;i<c.members.size();i++){
            var w=c.members.get(i);var p=c.spots.get(i);
            if(c.seats.containsKey(w)||w.getPose()==Pose.SLEEPING)continue;
            var approach=w.position().subtract(Vec3.atBottomCenterOf(p));
            boolean leavesFireClear=!w.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(c.fire).inflate(.10,0,.10));
            boolean atSpot=approach.horizontalDistance()<=1.45&&Math.abs(approach.y)<1.1&&leavesFireClear&&
                 (w!=c.host||w.distanceToSqr(c.fire.getCenter())<=8.6);
            if(!atSpot){
                ready=false;
                if(now-c.began>700&&!c.fired){end(c);return;}
                var nav=w.getNavigation();
                if(nav.isDone()||(!leavesFireClear && now%12==0)){
                    var path=nav.createPath(p,0);
                    if(path!=null&&path.canReach())nav.moveTo(path,.84);
                    if(Boolean.getBoolean("godone.qa.factionNight")&&now%40==0)
                        LOG.info("GODONE_FACTION_NIGHT_APPROACH actor={} actual={} target={} canReach={} away={}",w.getUUID(),w.position(),p,path!=null&&path.canReach(),approach.horizontalDistance());
                }
            }else w.getNavigation().stop();
        }
        if(!ready)return;
        if(!c.fired){
            if(!hold(c.host,Items.CAMPFIRE)||(now-c.began>770)){end(c);return;}
            if(c.nextCook==0){c.nextCook=now+15;return;}
            if(now<c.nextCook)return;
            c.fired=NativeCampfirePlacement.place(l,c.host,InteractionHand.MAIN_HAND,c.fire,Direction.NORTH);
            c.nextCook=0;
            if(c.fired)LOG.info("GODONE_FACTION_NIGHT_FIRE held_and_placed {}",c.fire);
            else if(Boolean.getBoolean("godone.qa.factionNight"))LOG.info("GODONE_FACTION_NIGHT_FIRE_RETRY at={} host={} block={}",c.fire,c.host.position(),l.getBlockState(c.fire));
            return;
        }
        if(local<NightCampClock.NIGHT)return;
        if(c.prayer.size()!=c.members.size()){
            if(c.prayerAt<0){c.prayerAt=now;for(var w:c.members)w.setShiftKeyDown(true);return;}
            if(now-c.prayerAt<50)return;
            for(var w:c.members){
                w.setShiftKeyDown(false);
                if(!c.prayer.contains(w)&&RoadPrayerWard.start(l,w)){c.prayer.add(w);
                    LOG.info("GODONE_FACTION_NIGHT_PRAYER at={} deity={}",w.position(),w.getPersistentData().getString("GodoneDeity"));}
            }
            if(c.prayer.size()!=c.members.size()){if(now-c.prayerAt>150)end(c);return;}
            c.nextCook=now+18;
        }
        if(local>=NightCampClock.BEDTIME){
            if(c.sleeping==0){
                clearBubble(c);
                for(var w:c.members){
                    if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
                    w.getNavigation().stop();w.setPose(Pose.SLEEPING);
                    if(w.getPose()==Pose.SLEEPING)c.sleeping++;
                }
                LOG.info("GODONE_FACTION_NIGHT_SLEEP count={} time={}",c.sleeping,local);
            }
            return;
        }
        if(c.meals<c.members.size()){
            if(!c.cook.isUsingItem())cook(c,now);
            if(c.meals==0)return;
        }
        for(int i=0;i<c.members.size();i++)if(!c.seats.containsKey(c.members.get(i)))sit(c,c.members.get(i),i);
        while(c.served<c.members.size()&&c.served<c.meals){
            var w=c.members.get(c.served++);
            if(hold(w,c.usesPot?c.plan.output():Items.BAKED_POTATO)){w.startUsingItem(InteractionHand.MAIN_HAND);c.eatAt=now;}
        }
        // Do not interrupt the real held-item eating animation with a gesture.
        if(c.served<c.members.size()||c.members.stream().anyMatch(Walker::isUsingItem)||now-c.eatAt<40)return;
        if(c.nextLine==0)c.nextLine=now+12;
        if(c.bubble!=null&&c.bubbleSpeaker!=null)placeBubble(c.bubble,c.bubbleSpeaker);
        if(now>=c.nextLine&&c.members.size()>1&&c.lines<4){
            var speaker=c.members.get(c.lines%c.members.size());var listener=c.members.get((c.lines+1)%c.members.size());
            String[] lines={"火够暖。你那边还好吧？","好。吃完了就歇一会儿。","明早再赶路。","嗯，我把碗收起来。"};
            speaker.getLookControl().setLookAt(listener,20,15);listener.getLookControl().setLookAt(speaker,20,15);
            // Reuse the normal Walker gesture channel: the same emote renderer
            // used by daytime greetings also receives this seated conversation.
            if(c.lines==0)speaker.setGesture(now,SocialGesture.WAVE);
            else if(c.lines==1)speaker.setGesture(now,SocialGesture.CLAP);
            show(c,speaker,lines[c.lines]);c.lines++;c.nextLine=now+72;
            LOG.info("GODONE_FACTION_NIGHT_TALK exchange={} actor={}",c.lines,speaker.getUUID());
        }else if(c.lines>=4&&now>=c.nextLine)clearBubble(c);
    }
    private static boolean defend(Camp c,long now){
        boolean engaged=false;
        for(int i=0;i<c.members.size();i++){
            var guard=c.members.get(i);
            if(!c.duties.get(i).contains(Duty.GUARD)||guard.getPose()==Pose.SLEEPING||
                    RoadPrayerWard.protects(guard)||guard.isPassenger())continue;
            var threat=c.level.getEntitiesOfClass(Mob.class,guard.getBoundingBox().inflate(2.8,1.6,2.8),
                    m->m.isAlive()&&m.getType().getCategory()==MobCategory.MONSTER&&guard.hasLineOfSight(m)
                        &&c.members.contains(m.getTarget())).stream()
                 .min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
            if(threat==null)continue;
            engaged|=guard==c.host;
            guard.getLookControl().setLookAt(threat,30,25);
            if(guard.distanceToSqr(threat)<=6.25&&now>=c.lastDefense.getOrDefault(guard.getUUID(),0L)){
                guard.swing(InteractionHand.MAIN_HAND,true);
                guard.doHurtTarget(threat);
                c.lastDefense.put(guard.getUUID(),now+22);
                LOG.info("GODONE_FACTION_NIGHT_DEFENSE guard={} threat={}",guard.getUUID(),threat.getType());
            }
        }
        return engaged&&!c.fired;
    }
    private static boolean prepare(Camp c,Item item){
        var cook=c.cook;
        if(!cook.getMainHandItem().is(item)&&!pack(cook).hasAnyOf(Set.of(item))){
            var suppliers=new ArrayList<Walker>();suppliers.add(c.quartermaster);suppliers.addAll(c.members);
            supplier:for(var helper:suppliers)if(helper!=cook){
                var spare=pack(helper);
                for(int i=0;i<spare.getContainerSize();i++)if(spare.getItem(i).is(item)){
                    keep(cook,spare.removeItem(i,1));helper.swing(InteractionHand.MAIN_HAND,true);break supplier;
                }
            }
        }
        return hold(cook,item);
    }
    private static void cook(Camp c,long now){
        var l=c.level;var w=c.cook;if(now<c.nextCook)return;
        if(!c.brew){
            if(c.plan==null&&NativeSupperPot.item()!=Items.AIR){
                var carried=c.members.stream().flatMap(member->pack(member).getItems().stream()).toList();
                c.plan=NativeSupperPot.choose(l,carried,c.members.size());
            }
            if(c.plan==null){c.brew=true;return;}
            if(!c.heldForClick){
                if(!prepare(c,NativeSupperPot.item())){c.brew=true;return;}
                c.heldForClick=true;c.nextCook=now+16;return;
            }
            if(NativeSupperPot.place(l,w,c.pot)){c.usesPot=true;LOG.info("GODONE_FACTION_NIGHT_POT pos={} recipe={}",c.pot,c.plan.recipe());}
            else if(Boolean.getBoolean("godone.qa.factionNight"))LOG.info("GODONE_FACTION_NIGHT_POT_REFUSED position={} cookDistance={} item={}",c.pot,w.distanceToSqr(c.pot.getCenter()),w.getMainHandItem());
            c.heldForClick=false;c.brew=true;c.nextCook=now+18;return;
        }
        if(c.usesPot){
            int slots=c.plan.clicks().size(),targets=c.members.size()*slots;
            if(c.ingredients<targets){
                int next=c.ingredients%slots;var item=c.plan.clicks().get(next);
                if(!c.heldForClick){
                    if(!prepare(c,item))return;
                    c.heldForClick=true;c.nextCook=now+13;return;
                }
                if(NativeSupperPot.add(l,w,c.pot,c.plan,next)){
                    c.ingredients++;c.heldForClick=false;LOG.info("GODONE_FACTION_NIGHT_CLICK ingredient={}",item);
                }
                c.nextCook=now+15;
            }
            var meal=NativeSupperPot.serve(l,w,c.pot,c.plan);
            if(!meal.isEmpty()){
                var recipient=c.members.get(c.meals%c.members.size());
                if(c.server!=recipient){keep(c.server,meal);give(c.server,recipient,c.plan.output());}
                else keep(recipient,meal);
                c.meals++;
                LOG.info("GODONE_FACTION_NIGHT_MEAL native_pot={} recipe={} recipient={}",c.pot,c.plan.recipe(),recipient.getUUID());
            }
        }else{
            if(!c.vanillaFuel&&prepare(c,Items.POTATO)){
                c.vanillaFuel=NativeCampCooking.tryCook(l,w,InteractionHand.MAIN_HAND,c.fire,
                    ()->NativeCampfirePlacement.owns(l,c.host,c.fire))==NativeCampCooking.Result.STARTED;
            }
            for(var e:l.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(c.fire).inflate(1),
                    item->item.getItem().is(Items.BAKED_POTATO))){
                var recipient=c.members.get(c.meals%c.members.size());
                keep(recipient,e.getItem().copy());e.discard();c.meals++;c.vanillaFuel=false;break;
            }
            c.nextCook=now+10;
        }
    }
    private static void give(Walker from,Walker to,Item item){
        var inventory=pack(from);
        for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i).is(item)){
            keep(to,inventory.removeItem(i,1));from.swing(InteractionHand.MAIN_HAND,true);return;
        }
    }
    private static void sit(Camp c,Walker w,int index){
        if(w.isPassenger())return;
        var feet=c.spots.get(index);
        var seat=new ArmorStand(c.level,feet.getX()+.5,feet.getY()+.13,feet.getZ()+.5);
        var flags=new CompoundTag();flags.putBoolean("Marker",true);flags.putBoolean("Invisible",true);
        flags.putBoolean("NoGravity",true);flags.putBoolean("Invulnerable",true);seat.load(flags);
        seat.setPos(feet.getX()+.5,feet.getY()+.16,feet.getZ()+.5);
        seat.addTag("godone_ephemeral_camp_seat");
        var d=c.fire.getCenter().subtract(seat.position());float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        seat.setYRot(yaw);w.setYRot(yaw);w.setYBodyRot(yaw);w.setYHeadRot(yaw);
        if(c.level.addFreshEntity(seat)&&w.startRiding(seat,true)){c.seats.put(w,seat);LOG.info("GODONE_FACTION_NIGHT_SIT actor={}",w.getUUID());}
        else seat.discard();
    }
    private static void clearBubble(Camp c){if(c.bubble!=null){c.bubble.discard();c.bubble=null;c.bubbleSpeaker=null;}}
    private static void show(Camp c,Walker w,String line){
        clearBubble(c);
        var text=EntityType.TEXT_DISPLAY.create(c.level);if(text==null)return;
        var tag=new CompoundTag();
        tag.putString("text",Component.Serializer.toJson(Component.literal("▸ ").withColor(0xe9c98d)
            .append(Component.literal(line).withColor(0xfff3dc)),c.level.registryAccess()));
        tag.putString("billboard","center");tag.putString("alignment","center");tag.putInt("background",0xe52a211c);
        tag.putBoolean("shadow",true);tag.putInt("line_width",120);tag.putFloat("view_range",.42f);
        var light=new CompoundTag();light.putInt("block",15);light.putInt("sky",15);tag.put("brightness",light);
        text.load(tag);placeBubble(text,w);text.addTag("godone_ephemeral_camp_seat");
        if(c.level.addFreshEntity(text)){c.bubble=text;c.bubbleSpeaker=w;}
    }
    private static void placeBubble(Display.TextDisplay text,Walker speaker){
        text.setPos(speaker.getX(),speaker.getEyeY()+.42,speaker.getZ());
    }
    private static void end(Camp c){
        if(c.done)return;c.done=true;clearBubble(c);
        for(var w:c.members){camps.remove(w.getUUID(),c);RoadPrayerWard.stop(w);w.setShiftKeyDown(false);
            if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
            if(w.getPose()==Pose.SLEEPING&&w.getSleepingPos().isEmpty())w.setPose(Pose.STANDING);
            stow(w);w.getNavigation().stop();}
        if(c.usesPot&&NativeSupperPot.pack(c.level,c.cook,c.pot))keep(c.cook,new ItemStack(NativeSupperPot.item()));
        if(NativeCampfirePlacement.finish(c.level,c.host,c.fire)&&!c.usesPot
                && c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        else if(c.usesPot&&c.level.isEmptyBlock(c.pot)&&NativeCampfirePlacement.owns(c.level,c.host,c.fire)
                &&c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        LOG.info("GODONE_FACTION_NIGHT_DAWN fire={}",c.fire);
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%5!=0)return;
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())advance(camp);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())end(camp);
    }
}
