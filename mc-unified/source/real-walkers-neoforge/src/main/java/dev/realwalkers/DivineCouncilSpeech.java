package dev.realwalkers;

import angelgate.Gate;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Local, persisted floor control for the real Heaven council. Does not send global chat. */
@EventBusSubscriber(modid="realwalkers")
public final class DivineCouncilSpeech extends SavedData {
    static final Factory<DivineCouncilSpeech> FACTORY=new Factory<>(DivineCouncilSpeech::new,DivineCouncilSpeech::read,null);
    private static final int TEXT_LIMIT=96,ROLL_CALL=100,PLAYER_TURN=250,NPC_LINE=95,PLAYER_LINE=95;
    private static final String BUBBLE="godone_divine_floor_bubble";
    private final List<DivineMeeting.Seat> turns=new ArrayList<>();
    private long meeting,deadline;
    private int cursor;
    private String line="";
    private UUID bubble;
    private boolean opened;

    static DivineCouncilSpeech get(MinecraftServer s){
        return s.overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_divine_council_speech");
    }
    /** Real current speaker only. Law proposals must check this against the authenticated sender. */
    static Optional<DivineMeeting.Seat> currentSpeaker(MinecraftServer s){
        var floor=get(s);var meeting=DivineMeeting.get(s);var heaven=s.getLevel(Gate.HEAVEN);
        var seat=floor.next();
        if(heaven==null||seat==null||!floor.opened||floor.meeting!=meeting.due||
            floor.deadline<=DivineMeeting.clock(s)||present(heaven,meeting,seat)==null)return Optional.empty();
        return Optional.of(seat);
    }
    /** Snapshot to freeze at ballot opening, including seated voting audience without floor rights. */
    static List<DivineMeeting.Seat> frozenPresentEligible(MinecraftServer s){
        var meeting=DivineMeeting.get(s);var heaven=s.getLevel(Gate.HEAVEN);long now=DivineMeeting.clock(s);
        if(heaven==null||meeting.hall==null||meeting.due==0||now<meeting.due||
            now>=meeting.due+DivineMeeting.SESSION)return List.of();
        return meeting.agenda.stream().filter(seat->present(heaven,meeting,seat)!=null)
            .sorted(Comparator.comparingInt(DivineMeeting.Seat::office)).toList();
    }
    static double clockwise(BlockPos center,BlockPos p){
        double a=Math.atan2(p.getX()-center.getX(),center.getZ()-p.getZ());
        return a<0?a+2*Math.PI:a;
    }
    static List<DivineMeeting.Seat> order(BlockPos hall,List<DivineMeeting.Seat> eligible){
        var center=DivineCloudHall.focus(hall,DivineOffices.ANGEL);
        var seenOffices=new HashSet<Integer>();var seenProxies=new HashSet<UUID>();
        return eligible.stream()
            .filter(s->DivineGallery.isSpeakerOffice(s.office())&&!DivineOffices.DEMON_ID.equals(s.deity()))
            .sorted(Comparator
                .comparingInt((DivineMeeting.Seat s)->DivineOffices.ANGEL_ID.equals(s.deity())?0:DivineOffices.DRAGON_ID.equals(s.deity())?2:1)
                .thenComparingDouble(s->clockwise(center,DivineGallery.mainSeat(hall,s.office())))
                .thenComparingDouble(s->DivineGallery.mainSeat(hall,s.office()).distSqr(center))
                .thenComparingInt(DivineMeeting.Seat::office))
            .filter(s->!seenOffices.contains(s.office())&&!seenProxies.contains(s.proxy().id()))
            .peek(s->{seenOffices.add(s.office());seenProxies.add(s.proxy().id());})
            .toList();
    }
    static String clean(String raw){
        var out=new StringBuilder();
        raw.strip().codePoints().filter(c->!Character.isISOControl(c)&&Character.getType(c)!=Character.FORMAT&&c!=0xa7)
            .limit(TEXT_LIMIT).forEach(out::appendCodePoint);
        return out.toString().strip();
    }
    static Entity present(ServerLevel heaven,DivineMeeting d,DivineMeeting.Seat seat){
        if(!seat.proxy().equals(d.roster.get(seat.deity()))||DivineOffices.DEMON_ID.equals(seat.deity())||
            !d.arrived.contains(seat.proxy().id())||d.hall==null||!DivineGalleryAttendance.physicallyHere(heaven,d.hall,seat))return null;
        return heaven.getEntity(seat.proxy().id());
    }
    private void despawn(ServerLevel heaven){
        if(bubble!=null&&heaven.getEntity(bubble) instanceof Display.TextDisplay e&&e.getTags().contains(BUBBLE))e.discard();
        bubble=null;
    }
    private boolean show(ServerLevel heaven,Entity actor,String text){
        if(bubble!=null&&heaven.getEntity(bubble) instanceof Display.TextDisplay d&&d.getTags().contains(BUBBLE))return true;
        var e=EntityType.TEXT_DISPLAY.create(heaven);if(e==null)return false;
        var n=new CompoundTag();
        n.putString("text",Component.Serializer.toJson(Component.literal(text),heaven.registryAccess()));
        n.putString("billboard","center");n.putInt("line_width",190);n.putInt("background",0xDA16121F);
        n.putBoolean("shadow",true);n.putFloat("view_range",0.95F);n.putBoolean("see_through",false);
        e.load(n);e.setPos(actor.getX(),actor.getY()+actor.getBbHeight()+0.24,actor.getZ());e.addTag(BUBBLE);
        if(!heaven.addFreshEntity(e))return false;
        bubble=e.getUUID();setDirty();return true;
    }
    private DivineMeeting.Seat next(){return cursor<turns.size()?turns.get(cursor):null;}
    private void advance(ServerLevel heaven){
        despawn(heaven);cursor++;deadline=0;line="";setDirty();
    }
    private static String prepared(String deity){
        if(DivineOffices.ANGEL_ID.equals(deity))return "会议开始。请各席依次发言。";
        if(DivineOffices.DRAGON_ID.equals(deity))return "龙神席已到。请记录今日议程。";
        return "本席已到。请记录今日议程。";
    }
    private void reset(ServerLevel heaven){
        despawn(heaven);turns.clear();meeting=0;deadline=0;cursor=0;line="";opened=false;setDirty();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(s.getTickCount()%10!=0)return;
        var meeting=DivineMeeting.get(s);var floor=get(s);
        if(meeting.due==0&&floor.meeting==0)return;
        var heaven=s.getLevel(Gate.HEAVEN);if(heaven==null)return;
        long now=DivineMeeting.clock(s);
        if(meeting.due==0||now>=meeting.due+DivineMeeting.SESSION){if(floor.meeting!=0)floor.reset(heaven);return;}
        if(meeting.hall==null||now<meeting.due+ROLL_CALL)return;
        if(floor.meeting!=meeting.due){
            var eligible=meeting.agenda.stream().filter(a->present(heaven,meeting,a)!=null).toList();
            // Avoid permanently freezing an empty queue while legitimate proxies are still arriving.
            if(eligible.isEmpty()){if(floor.meeting!=0)floor.reset(heaven);return;}
            floor.reset(heaven);floor.meeting=meeting.due;
            floor.turns.addAll(order(meeting.hall,eligible));floor.opened=true;floor.setDirty();
        }
        if(!floor.opened||DivineLawCouncil.onVote(s))return;
        var current=floor.next();if(current==null)return;
        var actor=present(heaven,meeting,current);
        if(actor==null||floor.deadline!=0&&now>=floor.deadline){floor.advance(heaven);return;}
        if(floor.deadline==0){
            floor.deadline=now+(actor instanceof ServerPlayer?PLAYER_TURN:NPC_LINE);
            if(actor instanceof ServerPlayer p){
                p.displayClientMessage(Component.literal("轮到你发言：/council speak <发言>  或  /council pass"),true);
            }else {floor.line=prepared(current.deity());DivineLawCouncil.npcSuggestion(s,current);}
            floor.setDirty();
            System.out.println("GODONE_DIVINE_FLOOR deity="+current.deity()+" office="+(current.office()+1)+" proxy="+current.proxy().id());
        }
        if(!floor.line.isBlank())floor.show(heaven,actor,floor.line);
    }
    static int submit(ServerPlayer p,String line,boolean pass){
        var s=p.getServer();if(s==null)return 0;
        var status=get(s);var m=DivineMeeting.get(s);
        var here=s.getLevel(Gate.HEAVEN);
        var current=status.next();
        long now=DivineMeeting.clock(s);
        if(current==null||here!=p.serverLevel()||status.meeting!=m.due||!status.opened||status.deadline<=now||
            !status.line.isEmpty()||!current.proxy().player()||!current.proxy().id().equals(p.getUUID())||present(here,m,current)!=p){
            p.displayClientMessage(Component.literal("你没有当前发言权。"),true);return 0;
        }
        if(pass){status.advance(here);return 1;}
        var text=clean(line);
        if(text.isBlank()){p.displayClientMessage(Component.literal("发言不能为空。"),true);return 0;}
        status.line=text;status.deadline=now+PLAYER_LINE;status.setDirty();
        return 1;
    }
    @SubscribeEvent public static void reloadDisplay(EntityJoinLevelEvent e){
        if(!(e.getLevel() instanceof ServerLevel l)||!(e.getEntity() instanceof Display.TextDisplay d)||
            !d.getTags().contains(BUBBLE)||!e.loadedFromDisk())return;
        var s=l.getServer();var floor=get(s);
        if(floor.meeting!=DivineMeeting.get(s).due||floor.deadline<=DivineMeeting.clock(s)||
            !d.getUUID().equals(floor.bubble)||floor.line.isEmpty())e.setCanceled(true);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("council")
            .then(Commands.literal("speak").then(Commands.argument("statement",StringArgumentType.greedyString())
                .executes(c->submit(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"statement"),false))))
            .then(Commands.literal("pass").executes(c->submit(c.getSource().getPlayerOrException(),"",true))));
    }
    static DivineCouncilSpeech read(CompoundTag n,HolderLookup.Provider ignored){
        var d=new DivineCouncilSpeech();d.meeting=n.getLong("Meeting");d.deadline=n.getLong("Deadline");
        d.line=clean(n.getString("Line"));d.opened=n.getBoolean("Opened");
        if(n.hasUUID("Bubble"))d.bubble=n.getUUID("Bubble");
        var used=new HashSet<Integer>();
        for(var raw:n.getList("Turns",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)raw;int i=t.getInt("Office");var id=t.getString("Deity");
            if(!DivineGallery.isSpeakerOffice(i)||DivineOffices.DEMON_ID.equals(id)||!DivineMeeting.label(id)||!t.hasUUID("Proxy")||!used.add(i))continue;
            d.turns.add(new DivineMeeting.Seat(i,id,new DivineMeeting.Proxy(t.getUUID("Proxy"),t.getBoolean("Player"))));
        }
        d.cursor=Math.clamp(n.getInt("Cursor"),0,d.turns.size());
        return d;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
        n.putLong("Meeting",meeting);n.putLong("Deadline",deadline);n.putInt("Cursor",cursor);
        n.putString("Line",line);n.putBoolean("Opened",opened);if(bubble!=null)n.putUUID("Bubble",bubble);
        var list=new ListTag();
        for(var row:turns){var t=new CompoundTag();t.putInt("Office",row.office());t.putString("Deity",row.deity());
            t.putUUID("Proxy",row.proxy().id());t.putBoolean("Player",row.proxy().player());list.add(t);}
        n.put("Turns",list);return n;
    }
}
