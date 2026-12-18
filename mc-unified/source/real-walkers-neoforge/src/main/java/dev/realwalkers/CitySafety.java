package dev.realwalkers;

import java.util.*;
import dev.realwalkers.encounter.GodoneRestraints;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Fictional town safety on existing entities. Reports are distinct from faction warrants. */
@EventBusSubscriber(modid="realwalkers")
public final class CitySafety extends SavedData {
    static final Factory<CitySafety> FACTORY=new Factory<>(CitySafety::new,CitySafety::load,null);
    static final int MAX_CASES=512, MAX_LIVE_PER_TOWN=4, MAX_MOTIONS=4;
    static final String PROPERTY="GodoneCrimeProperty", COOLDOWN="GodoneCivicOffense" , DETAINED="GodoneCivicDetained";
    enum Crime { THEFT("偷窃"), ROBBERY("抢夺"), ASSAULT("袭扰"), SHOP_THEFT("未付款离店"); final String title; Crime(String s){title=s;} }
    enum Stage { UNKNOWN, REPORTED, DETAINED, JAILED, RESOLVED, EXPIRED }
    record Case(UUID id,String town,Crime crime,UUID suspect,UUID victim,UUID witness,BlockPos scene,long when,Stage stage,boolean recovered){
        Case resolve(Stage newStage,boolean back){return new Case(id,town,crime,suspect,victim,witness,scene,when,newStage,back);}
        boolean open(){return stage==Stage.UNKNOWN||stage==Stage.REPORTED||stage==Stage.DETAINED||stage==Stage.JAILED;}
    }
    record Errand(Walker actor,Walker other,Crime crime,String town,long expires) {}
    record Hold(UUID officer,long until) {}
    final LinkedHashMap<UUID,Case> cases=new LinkedHashMap<>();
    final Map<UUID,Errand> errands=new HashMap<>();
    final Map<UUID,Hold> holds=new HashMap<>();
    final Map<String,Long> lastAmbient=new HashMap<>();
    static CitySafety get(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_city_safety");}
    static boolean ownsMotion(Walker w){return w.level() instanceof ServerLevel l&&get(l).errands.containsKey(w.getUUID());}
    static boolean same(ServerLevel l,String town,LivingEntity e){return town.equals(WantedWarrants.location(l,e.blockPosition()));}
    static boolean available(Walker w){
        return w.isAlive()&&!w.isSleeping()&&!w.isPassenger()&&!w.isVehicle()&&!w.isLawfullyRestrained()
            &&!w.isDuelParticipant()&&!CityGateGuards.ownsMotion(w)&&!CityPatrols.ownsMotion(w)
            &&!WantedSightWatch.isPolice(w)&&!JusticePrecinct.owns(w);
    }
    static SimpleContainer inventory(Walker w){
        return ((Object)w instanceof WorkerInventory i)?i.realwalkersWorkInventory():null;
    }
    static boolean supports(Crime crime,ItemStack item){
        return (crime==Crime.THEFT||crime==Crime.ROBBERY)&&!item.isEmpty()&&!item.has(DataComponents.CONTAINER)
          &&!item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(PROPERTY)
          &&GuardKit.originalOwner(item).isEmpty()
          &&(item.has(DataComponents.FOOD)||item.is(Items.WHEAT)||item.is(Items.STRING)||item.is(Items.PAPER));
    }
    static int slot(Crime crime,SimpleContainer from){
        if(from==null)return -1;
        for(int i=0;i<from.getContainerSize();i++)if(supports(crime,from.getItem(i)))return i;
        return -1;
    }
    static int empty(SimpleContainer from){
        if(from==null)return -1;
        for(int i=0;i<from.getContainerSize();i++)if(from.getItem(i).isEmpty())return i;
        return -1;
    }
    static boolean canSee(LivingEntity observer,LivingEntity actor,boolean face){
        var v=actor.getEyePosition().subtract(observer.getEyePosition());
        return v.lengthSqr()<=11*11&&observer.hasLineOfSight(actor)
            &&(!face||observer.getViewVector(1).dot(v.normalize())>.20);
    }
    static boolean roomFor(CitySafety d,String town,UUID suspect){
        if(d.cases.values().stream().filter(c->c.town.equals(town)&&c.open()).count()>=MAX_LIVE_PER_TOWN)return false;
        if(d.cases.values().stream().anyMatch(c->c.open()&&suspect.equals(c.suspect)))return false;
        if(d.cases.size()<MAX_CASES)return true;
        for(var i=d.cases.values().iterator();i.hasNext();)if(!i.next().open()){i.remove();return true;}
        return false;
    }
    void put(Case c){cases.put(c.id,c);setDirty();}
    static void recordAssault(ServerLevel l,String town,LivingEntity suspect,Walker victim,Walker witness){
        if(witness==null||suspect==witness||!same(l,town,suspect)||!same(l,town,victim)||!same(l,town,witness))return;
        var d=get(l);if(!roomFor(d,town,suspect.getUUID()))return;
        d.put(new Case(UUID.randomUUID(),town,Crime.ASSAULT,suspect.getUUID(),victim.getUUID(),witness.getUUID(),
              victim.blockPosition(),l.getGameTime(),Stage.REPORTED,false));
        CityPatrols.request(l,town,suspect,victim.blockPosition());
    }
    public static void unpaid(ServerLevel l,String town,ServerPlayer p,BlockPos shop,UUID token){
        if(p.isCreative()||p.isSpectator()||!town.equals(WantedWarrants.location(l,shop)))return;
        var d=get(l);if(d.cases.containsKey(token)||!roomFor(d,town,p.getUUID()))return;
        d.put(new Case(token,town,Crime.SHOP_THEFT,p.getUUID(),null,null,shop,l.getGameTime(),Stage.REPORTED,false));
        if(p.serverLevel()==l&&same(l,town,p))CityPatrols.request(l,town,p,shop);
    }
    static UUID commit(ServerLevel l,Errand e){
        var from=e.actor;var victim=e.other;var d=get(l);
        if(e.crime==Crime.SHOP_THEFT||!roomFor(d,e.town,from.getUUID())||!available(from)||!available(victim)
           ||!same(l,e.town,from)||!same(l,e.town,victim)||from.distanceToSqr(victim)>6.25||!from.hasLineOfSight(victim))return null;
        var id=UUID.randomUUID();var orig=inventory(victim);var target=inventory(from);
        int src=slot(e.crime,orig),dest=empty(target);
        if(e.crime!=Crime.ASSAULT&&(src<0||dest<0))return null;
        Walker witness=null;
        if(e.crime!=Crime.THEFT&&canSee(victim,from,false))witness=victim;
        else for(var seen:l.getEntitiesOfClass(Walker.class,victim.getBoundingBox().inflate(8,2,8),
                w->w!=from&&w!=victim&&w.isAlive()&&!w.isSleeping()&&same(l,e.town,w))){
            if(canSee(seen,from,true)&&canSee(seen,victim,false)){witness=seen;break;}
        }
        if(e.crime==Crime.ASSAULT){
            if(!victim.hurt(l.damageSources().mobAttack(from),1.0f))return null;
            var existing=d.cases.values().stream().filter(c->c.open()&&c.suspect.equals(from.getUUID())).findFirst();
            if(existing.isPresent())return existing.get().id;
        }else{
            var item=orig.getItem(src).copyWithCount(1);
            CustomData.update(DataComponents.CUSTOM_DATA,item,tag->tag.putUUID(PROPERTY,id));
            orig.removeItem(src,1);target.setItem(dest,item);orig.setChanged();target.setChanged();
        }
        from.swing(InteractionHand.MAIN_HAND);
        d.put(new Case(id,e.town,e.crime,from.getUUID(),victim.getUUID(),witness==null?null:witness.getUUID(),
            victim.blockPosition(),l.getGameTime(),witness==null?Stage.UNKNOWN:Stage.REPORTED,false));
        if(witness!=null){
            TownReputation.confirmIncident(l,e.town,from,victim,witness,e.crime);
            CityPatrols.request(l,e.town,from,victim.blockPosition());
        }
        return id;
    }
    static boolean returnProperty(ServerLevel l,Case c,Walker offender){
        if(c.crime!=Crime.THEFT&&c.crime!=Crime.ROBBERY||c.victim==null
           ||!(l.getEntity(c.victim) instanceof Walker victim)||!victim.isAlive()||!same(l,c.town,victim)
           ||victim.distanceToSqr(offender)>12*12)return false;
        var from=inventory(offender);var to=inventory(victim);int vacant=empty(to);
        if(from==null||vacant<0)return false;
        for(int i=0;i<from.getContainerSize();i++){
            var item=from.getItem(i);var data=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            if(item.getCount()!=1||!data.hasUUID(PROPERTY)||!c.id.equals(data.getUUID(PROPERTY)))continue;
            var restitution=item.copy();data.remove(PROPERTY);
            if(data.isEmpty())restitution.remove(DataComponents.CUSTOM_DATA);else restitution.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            from.setItem(i,ItemStack.EMPTY);to.setItem(vacant,restitution);to.setChanged();from.setChanged();
            return true;
        }
        return false;
    }
    /** Called only by the actual on-duty patrol after following a reported target on foot. */
    static boolean isReported(ServerLevel l,String town,UUID suspect){
        return get(l).cases.values().stream().anyMatch(c->c.stage==Stage.REPORTED&&c.town.equals(town)&&c.suspect.equals(suspect));
    }
    static boolean attend(ServerLevel l,String town,Walker guard,LivingEntity suspect){
        if(!JusticePrecinct.officer(guard)||!same(l,town,guard)||!same(l,town,suspect)
           ||!guard.hasLineOfSight(suspect)||guard.distanceToSqr(suspect)>8.9||!suspect.isAlive()
           ||guard.isLawfullyRestrained())return false;
        var d=get(l);
        var c=d.cases.values().stream().filter(x->x.stage==Stage.REPORTED&&x.town.equals(town)&&x.suspect.equals(suspect.getUUID())).findFirst().orElse(null);
        if(c==null)return false;
        if(suspect instanceof ServerPlayer p&&!p.isCreative()&&!p.isSpectator()){
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,1,false,false,true));
            p.displayClientMessage(Component.literal("巡逻队已拦查："+c.crime.title+"。"),true);
            // Interception is not a player arrest or confiscation.
            d.put(c.resolve(Stage.RESOLVED,false));return true;
        }
        if(!(suspect instanceof Walker offender)||!available(offender))return false;
        GuardKit.issue(guard);
        var bag=inventory(guard);
        if(bag==null)return false;
        int rope=-1;
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).is(GodoneRestraints.ITEM.get())){rope=i;break;}
        if(rope<0)return false;
        var kit=bag.getItem(rope);var held=guard.getMainHandItem();
        bag.setItem(rope,ItemStack.EMPTY);guard.setItemInHand(InteractionHand.MAIN_HAND,kit);
        boolean stopped=GodoneRestraints.authorize(guard,offender,20)&&GodoneRestraints.arrest(guard,offender);
        if(stopped)guard.swing(InteractionHand.MAIN_HAND);
        guard.setItemInHand(InteractionHand.MAIN_HAND,held);bag.setItem(rope,kit);
        if(!stopped)return false;
        offender.stopWalking();
        var hold=new Hold(guard.getUUID(),l.getGameTime()+120);
        offender.getPersistentData().putUUID(DETAINED,hold.officer);d.holds.put(offender.getUUID(),hold);
        d.put(c.resolve(Stage.DETAINED,returnProperty(l,c,offender)));
        CivicCell.begin(l,town,guard,offender);
        return true;
    }
    static void acceptHandover(ServerLevel l,String town,Walker officer,Walker accused){
        var d=get(l);var hold=new Hold(officer.getUUID(),l.getGameTime()+120);
        accused.getPersistentData().putUUID(DETAINED,hold.officer);d.holds.put(accused.getUUID(),hold);
        for(var c:new ArrayList<>(d.cases.values()))if(c.town.equals(town)&&c.suspect.equals(accused.getUUID())&&
            (c.stage==Stage.REPORTED||c.stage==Stage.UNKNOWN))d.put(c.resolve(Stage.DETAINED,c.recovered));
        CivicCell.begin(l,town,officer,accused);
    }
    static void jailed(ServerLevel l,UUID id){
        var d=get(l);
        for(var c:new ArrayList<>(d.cases.values()))if(c.suspect.equals(id)&&c.stage==Stage.DETAINED)d.put(c.resolve(Stage.JAILED,c.recovered));
    }
    static void free(ServerLevel l,CitySafety d,UUID id,Hold hold){
        if(l.getEntity(id) instanceof Walker who){
            GodoneRestraints.releaseCivicHold(hold.officer,who);who.getPersistentData().remove(DETAINED);
        }
        d.holds.remove(id);
        for(var c:new ArrayList<>(d.cases.values()))
            if(c.suspect.equals(id)&&(c.stage==Stage.DETAINED||c.stage==Stage.JAILED))d.put(c.resolve(Stage.RESOLVED,c.recovered));
    }
    static Crime disposition(UUID id){return switch(Math.floorMod(id.hashCode(),13)){
        case 0->Crime.THEFT;case 1->Crime.ROBBERY;case 2->Crime.ASSAULT;default->null;
    };}
    static void nominate(ServerLevel l,ServerPlayer p){
        var d=get(l);String town=WantedWarrants.location(l,p.blockPosition());
        if(town.isEmpty()&&p.isSpectator())town=JusticePrecinct.get(l).sites.entrySet().stream()
            .filter(x->x.getValue().office().distSqr(p.blockPosition())<=40*40)
            .min(Comparator.comparingDouble(x->x.getValue().office().distSqr(p.blockPosition())))
            .map(Map.Entry::getKey).orElse("");
        final var district=town;
        var roster=CityPatrols.get(l).towns.get(town);long now=l.getGameTime();
        if(town.isEmpty()||roster==null||roster.roster.isEmpty()||d.errands.size()>=MAX_MOTIONS
           ||now<d.lastAmbient.getOrDefault(town,0L))return;
        // The observer is not a participant: spectator height must not suppress ground-level city events.
        var lens=p.getBoundingBox().inflate(30,p.isSpectator()?24:3,30);
        var nearby=l.getEntitiesOfClass(Walker.class,lens,
                w->available(w)&&same(l,district,w)&&!RoadTravelers.ownsMotion(w)&&!FactionNightCamp.ownsMotion(w)
                   &&!dev.realwalkers.territory.NpcPhysicalShopping.ownsMotion(w));
        if(nearby.size()<4)return; // Small towns must not turn every resident into an offender.
        for(var from:nearby.stream().limit(12).toList()){
            var crime=disposition(from.getUUID());
            if(crime==null||d.errands.containsKey(from.getUUID())||from.getPersistentData().getLong(COOLDOWN)>now||!roomFor(d,town,from.getUUID()))continue;
            if(crime!=Crime.ASSAULT&&empty(inventory(from))<0)continue;
            for(var victim:nearby.stream().limit(12).toList()){
                if(victim==from||victim.distanceToSqr(from)>18*18||d.errands.containsKey(victim.getUUID())
                   ||crime!=Crime.ASSAULT&&slot(crime,inventory(victim))<0)continue;
                boolean nav=false;
                for(var face:Direction.Plane.HORIZONTAL){
                    var at=victim.blockPosition().relative(face,2);
                    if(!CityPatrols.walkable(l,at)||!town.equals(WantedWarrants.location(l,at)))continue;
                    var path=from.getNavigation().createPath(at,0);
                    if(CityPatrols.sameLoadedPath(l,path,town)&&from.getNavigation().moveTo(path,.75)){nav=true;break;}
                }
                if(!nav){d.lastAmbient.put(town,now+180);return;}
                d.errands.put(from.getUUID(),new Errand(from,victim,crime,town,now+240));
                d.lastAmbient.put(town,now+1800);from.getPersistentData().putLong(COOLDOWN,now+24000);return;
            }
        }
        d.lastAmbient.put(town,now+600);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        int tick=e.getServer().getTickCount();if(tick%10!=0)return;
        var l=e.getServer().overworld();if(l.players().isEmpty())return;
        var d=get(l);long now=l.getGameTime();
        for(var item:new ArrayList<>(d.errands.values())){
            if(item.expires<=now||!available(item.actor)||!available(item.other)){d.errands.remove(item.actor.getUUID());continue;}
            if(item.actor.distanceToSqr(item.other)<=6.25&&item.actor.hasLineOfSight(item.other)){
                item.actor.getNavigation().stop();commit(l,item);d.errands.remove(item.actor.getUUID());
            }else if(item.actor.getNavigation().isDone())d.errands.remove(item.actor.getUUID());
        }
        JusticePrecinct.autoSetup(l,tick);CivicCell.logic(l);JusticePrecinct.tick(l,d);
        for(var hold:new ArrayList<>(d.holds.entrySet()))
            if(hold.getValue().until<=now&&!CivicCell.hasCase(l,hold.getKey())&&l.getEntity(hold.getKey())!=null)
                free(l,d,hold.getKey(),hold.getValue());
        if(tick%60==0){
            int dispatched=0;
            for(var c:new ArrayList<>(d.cases.values())){
                if((c.stage==Stage.DETAINED||c.stage==Stage.JAILED)&&!d.holds.containsKey(c.suspect)&&!CivicCell.hasCase(l,c.suspect)){d.put(c.resolve(Stage.RESOLVED,c.recovered));continue;}
                if((c.stage==Stage.UNKNOWN||c.stage==Stage.REPORTED)&&now-c.when>=24000){d.put(c.resolve(Stage.EXPIRED,false));continue;}
                if(c.stage==Stage.REPORTED&&dispatched<2&&l.getEntity(c.suspect) instanceof LivingEntity a&&a.isAlive()
                    &&CityPatrols.request(l,c.town,a,c.scene))dispatched++;
            }
        }
        if(tick%120==0)nominate(l,l.players().get(Math.floorMod(tick/120,l.players().size())));
    }
    @SubscribeEvent public static void join(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e){
        if(e.getLevel() instanceof ServerLevel l&&e.getEntity() instanceof Walker w&&w.getPersistentData().hasUUID(DETAINED)){
            var owner=w.getPersistentData().getUUID(DETAINED);
            if(CivicCell.hasCase(l,w.getUUID()))get(l).holds.putIfAbsent(w.getUUID(),new Hold(owner,l.getGameTime()));
            else {GodoneRestraints.releaseCivicHold(owner,w);w.getPersistentData().remove(DETAINED);}
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_city_cases").requires(s->s.hasPermission(2)).executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var a=WantedWarrants.location(l,p.blockPosition());
            if(a.isEmpty())return 0;
            var recent=get(l).cases.values().stream().filter(x->x.town.equals(a)).sorted(Comparator.comparingLong(Case::when).reversed()).limit(5).toList();
            c.getSource().sendSuccess(()->Component.literal("当地治安记录："+recent.size()+" 起（最近五起）"),false);
            for(var t:recent)c.getSource().sendSuccess(()->Component.literal(t.crime.title+"｜"+switch(t.stage){
                case UNKNOWN->"未报案";case REPORTED->"已报案";case DETAINED->"已控制";case JAILED->"已入牢房";case RESOLVED->"已处理";case EXPIRED->"失效";
            }+(t.recovered?"｜物品已退还":"")),false);return 1;
        }));
    }
    static CitySafety load(CompoundTag tag,HolderLookup.Provider prov){
        var d=new CitySafety();
        for(var item:tag.getList("Cases",Tag.TAG_COMPOUND)){
            if(d.cases.size()>=MAX_CASES)break;
            var n=(CompoundTag)item;
            if(!n.hasUUID("Id")||!n.hasUUID("Suspect")||!TownReputation.validTown(n.getString("Town")))continue;
            try{
                var id=n.getUUID("Id");var c=new Case(id,n.getString("Town"),Crime.valueOf(n.getString("Crime")),n.getUUID("Suspect"),
                   n.hasUUID("Victim")?n.getUUID("Victim"):null,n.hasUUID("Witness")?n.getUUID("Witness"):null,BlockPos.of(n.getLong("Scene")),
                   n.getLong("When"),Stage.valueOf(n.getString("Stage")),n.getBoolean("Recovered"));
                d.cases.put(id,c);
            }catch(IllegalArgumentException ignored){}
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider prov){
        var rows=new ListTag();
        for(var c:cases.values()){
            var n=new CompoundTag();n.putUUID("Id",c.id);n.putString("Town",c.town);n.putString("Crime",c.crime.name());n.putUUID("Suspect",c.suspect);
            if(c.victim!=null)n.putUUID("Victim",c.victim);if(c.witness!=null)n.putUUID("Witness",c.witness);
            n.putLong("Scene",c.scene.asLong());n.putLong("When",c.when);n.putString("Stage",c.stage.name());n.putBoolean("Recovered",c.recovered);
            rows.add(n);
        }
        tag.put("Cases",rows);return tag;
    }
}
