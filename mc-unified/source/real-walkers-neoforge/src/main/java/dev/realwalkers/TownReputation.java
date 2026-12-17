package dev.realwalkers;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A town's reputation and an individual's memories are separate, world-local ledgers. */
@EventBusSubscriber(modid="realwalkers")
public final class TownReputation extends SavedData {
    static final Factory<TownReputation> FACTORY=new Factory<>(TownReputation::new,TownReputation::load,null);
    static final int MAX_ENTRIES=100_000, HISTORY=6;
    static final String FILE="godone_social_reputation";
    enum Act {
        TRADE(2,24000,"按规矩结账"), THEFT(-22,0,"带未付款商品离店"),
        ASSAULT(-12,160,"目击袭击居民"), PRIVATE_ASSAULT(-26,160,"本人被袭击"),
        ROBBERY(-18,160,"目击抢夺"), STOLEN_GOOD(-16,160,"目击偷窃"), BOUNTY(8,0,"依法交接通缉对象");
        final int amount, interval; final String text;
        Act(int amount,int interval,String text){this.amount=amount;this.interval=interval;this.text=text;}
    }
    record Key(String town,UUID holder,UUID person) {} // null holder: local public reputation
    record Memory(Act act,int points,long time) {}
    static final class Entry {
        int value;
        final Deque<Memory> history=new ArrayDeque<>();
        final EnumMap<Act,Long> repeats=new EnumMap<>(Act.class);
    }
    final Map<Key,Entry> rows=new HashMap<>();
    static TownReputation get(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,FILE);}
    static boolean validTown(String town){return town!=null&&town.matches("[a-zA-Z0-9_-]{1,64}");}
    static int bounded(int n){return Math.clamp(n,-100,100);}
    static int standing(int publ,int personal){return bounded((int)Math.round(.55*publ+.85*personal));}
    static String grade(int score){
        if(score>=60)return "敬重";if(score>=25)return "信赖";if(score>=8)return "友善";
        if(score<=-60)return "恶名昭著";if(score<=-25)return "戒备";if(score<=-8)return "不信任";return "中立";
    }
    boolean apply(Key key,Act act,long now){
        if(!validTown(key.town)||key.person==null||key.person.equals(key.holder))return false;
        var row=rows.get(key);
        if(row==null){if(rows.size()>=MAX_ENTRIES)return false;row=new Entry();rows.put(key,row);}
        var last=row.repeats.get(act);
        if(last!=null&&now-last<act.interval)return false;
        int prior=row.value;
        // Ordinary buying can rebuild moderate trust; it cannot buy a renowned reputation.
        int next=act==Act.TRADE?Math.max(prior,Math.min(24,prior+act.amount)):bounded(prior+act.amount);
        if(next==prior)return false;
        row.value=next;row.repeats.put(act,now);
        row.history.addFirst(new Memory(act,next-prior,now));
        while(row.history.size()>HISTORY)row.history.removeLast();
        setDirty(); return true;
    }
    int score(Key k){var row=rows.get(k);return row==null?0:row.value;}
    public static int publicStanding(ServerLevel l,String town,UUID who){return get(l).score(new Key(town,null,who));}
    public static int personalStanding(ServerLevel l,String town,UUID observer,UUID who){return get(l).score(new Key(town,observer,who));}
    static boolean qualifies(LivingEntity e){
        return e.isAlive()&&!e.isSpectator()&&(e instanceof Walker||e instanceof ServerPlayer p&&!p.isCreative());
    }
    static void publish(ServerLevel l,String town,LivingEntity who,Act act){
        if(l==l.getServer().overworld()&&qualifies(who))get(l).apply(new Key(town,null,who.getUUID()),act,l.getGameTime());
    }
    public static void trade(ServerLevel l,String town,LivingEntity buyer,BlockPos counter){
        if(!town.equals(WantedWarrants.location(l,counter)))return;
        publish(l,town,buyer,Act.TRADE);
    }
    public static void theft(ServerLevel l,String town,ServerPlayer person,BlockPos counter){
        if(!person.isCreative()&&!person.isSpectator()&&town.equals(WantedWarrants.location(l,counter)))
            get(l).apply(new Key(town,null,person.getUUID()),Act.THEFT,l.getGameTime());
    }
    static void bounty(ServerLevel l,String town,ServerPlayer hunter,Walker receiving){
        publish(l,town,hunter,Act.BOUNTY);
        if(qualifies(hunter))get(l).apply(new Key(town,receiving.getUUID(),hunter.getUUID()),Act.BOUNTY,l.getGameTime());
    }
    static void confirmIncident(ServerLevel l,String town,Walker actor,Walker victim,Walker witness,CitySafety.Crime crime){
        Act act=switch(crime){case THEFT->Act.STOLEN_GOOD;case ROBBERY->Act.ROBBERY;default->Act.ASSAULT;};
        var db=get(l);long now=l.getGameTime();
        db.apply(new Key(town,null,actor.getUUID()),act,now);
        db.apply(new Key(town,witness.getUUID(),actor.getUUID()),act,now);
    }
    static boolean sameTown(ServerLevel l,String town,Entity e){return town.equals(WantedWarrants.location(l,e.blockPosition()));}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hit(LivingDamageEvent.Post e){
        if(e.getNewDamage()<=0||!(e.getEntity() instanceof Walker victim)||!(victim.level() instanceof ServerLevel l)
            ||!(e.getSource().getEntity() instanceof LivingEntity actor)||actor==victim||actor.level()!=l||!qualifies(actor))return;
        if(victim.isDuelParticipant()||actor instanceof Walker w&&w.isDuelParticipant())return;
        var town=WantedWarrants.location(l,victim.blockPosition());
        if(town.isEmpty()||!sameTown(l,town,actor))return;
        // Existing lawful restraint/custody remains a separate authoritative system.
        if(actor instanceof Walker w&&(WantedSightWatch.isPolice(w)||CityPatrols.ownsMotion(w)))return;
        var db=get(l);var self=new Key(town,victim.getUUID(),actor.getUUID());var pub=new Key(town,null,actor.getUUID());
        long now=l.getGameTime();
        db.apply(self,Act.PRIVATE_ASSAULT,now);
        var prior=db.rows.get(pub);
        if(prior!=null&&prior.repeats.containsKey(Act.ASSAULT)&&now-prior.repeats.get(Act.ASSAULT)<Act.ASSAULT.interval)return;
        // At most six loaded witnesses evaluated; nobody sees through a wall or across a border.
        var candidates=l.getEntitiesOfClass(Walker.class,victim.getBoundingBox().inflate(9,3,9),
            person->person!=actor&&person!=victim&&qualifies(person)&&!person.isSleeping()&&sameTown(l,town,person));
        candidates.sort(Comparator.comparingDouble(victim::distanceToSqr));
        for(int i=0;i<Math.min(6,candidates.size());i++){
            var seen=candidates.get(i);if(!seen.hasLineOfSight(actor)||!seen.hasLineOfSight(victim))continue;
            var towards=actor.getEyePosition().subtract(seen.getEyePosition());
            if(seen.getViewVector(1).dot(towards.normalize())<.25)continue;
            db.apply(pub,Act.ASSAULT,now);
            db.apply(new Key(town,seen.getUUID(),actor.getUUID()),Act.ASSAULT,now);
            CitySafety.recordAssault(l,town,actor,victim,seen);
            break;
        }
    }
    static String reaction(int personal,int publicScore){
        if(personal<=-15)return "你之前伤过我。离我远一点。";
        return switch(grade(standing(publicScore,personal))){
            case "敬重","信赖"->"是你啊。镇上都信得过你。";
            case "友善"->"你好，见到你很高兴。";
            case "不信任","戒备","恶名昭著"->"有事直说，我还在忙。";
            default->"你好。有什么事吗？";
        };
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void talk(PlayerInteractEvent.EntityInteract e){
        if(e.isCanceled()||e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)
            ||!qualifies(p)||!p.getMainHandItem().isEmpty()||!p.isShiftKeyDown()
            ||!(e.getTarget() instanceof Walker w)||!w.isAlive()||w.isSleeping()||w.isLawfullyRestrained()
            ||p.distanceToSqr(w)>25||!p.hasLineOfSight(w))return;
        var l=p.serverLevel();var town=WantedWarrants.location(l,p.blockPosition());
        if(town.isEmpty()||!sameTown(l,town,w))return;
        var name=w.getDisplayName().getString();
        p.displayClientMessage(Component.literal(name+"： "+reaction(personalStanding(l,town,w.getUUID(),p.getUUID()),
             publicStanding(l,town,p.getUUID()))),true);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_reputation").executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var town=WantedWarrants.location(l,p.blockPosition());
            if(town.isEmpty()){c.getSource().sendFailure(Component.literal("你不在已登记的城镇领地内。"));return 0;}
            var entry=get(l).rows.get(new Key(town,null,p.getUUID()));var earned=entry==null?0:entry.value;
            c.getSource().sendSuccess(()->Component.literal("本地声望 ｜ "+town+" ｜ "+grade(earned)+"（"+earned+"）"),false);
            if(entry!=null)entry.history.stream().limit(3).forEach(m->c.getSource().sendSuccess(()->Component.literal(
                (m.points>0?"+":"")+m.points+"  "+m.act.text),false));
            return 1;
        }));
    }
    static TownReputation load(CompoundTag n,HolderLookup.Provider provider){
        var db=new TownReputation();
        for(var raw:n.getList("People",Tag.TAG_COMPOUND)){
            if(db.rows.size()>=MAX_ENTRIES)break;
            var tag=(CompoundTag)raw;var town=tag.getString("Town");if(!validTown(town)||!tag.hasUUID("Person"))continue;
            var observer=tag.hasUUID("Observer")?tag.getUUID("Observer"):null;var person=tag.getUUID("Person");
            if(person.equals(observer))continue;
            var entry=new Entry();entry.value=bounded(tag.getInt("Standing"));
            var repeated=tag.getCompound("Repeated");for(var act:Act.values())if(repeated.contains(act.name()))entry.repeats.put(act,repeated.getLong(act.name()));
            for(var item:tag.getList("Recent",Tag.TAG_COMPOUND)){
                if(entry.history.size()>=HISTORY)break;
                var event=(CompoundTag)item;
                try{entry.history.addLast(new Memory(Act.valueOf(event.getString("Act")),bounded(event.getInt("Points")),event.getLong("Time")));}
                catch(IllegalArgumentException ignored){}
            }
            db.rows.put(new Key(town,observer,person),entry);
        }
        return db;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
        var rowsNBT=new ListTag();rows.forEach((key,v)->{
            var row=new CompoundTag();row.putString("Town",key.town);row.putUUID("Person",key.person);
            if(key.holder!=null)row.putUUID("Observer",key.holder);
            row.putInt("Standing",v.value);
            var repeated=new CompoundTag();v.repeats.forEach((act,time)->repeated.putLong(act.name(),time));row.put("Repeated",repeated);
            var events=new ListTag();
            for(var m:v.history){var event=new CompoundTag();event.putString("Act",m.act.name());event.putInt("Points",m.points);
                event.putLong("Time",m.time);events.add(event);}
            row.put("Recent",events);rowsNBT.add(row);
        });
        n.put("People",rowsNBT);return n;
    }
}
