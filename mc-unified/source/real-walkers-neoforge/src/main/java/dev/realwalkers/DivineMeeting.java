package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import angelgate.Gate;
import dev.realwalkers.territory.TerritoryHundredRuntime;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** World-owned Heaven council. Administrative enrollment is explicit; attendance and notice are automatic. */
@EventBusSubscriber(modid="realwalkers")
public final class DivineMeeting extends SavedData {
    static final long TICKS_PER_MINUTE=1200, NOTICE=TICKS_PER_MINUTE, PREWARM=1200, GRACE=1800, SESSION=10*TICKS_PER_MINUTE;
    static final int LIMIT=DivineGalleryAttendance.RANK_CAPACITY,RADIUS=DivineGallery.RADIUS;
    static final String CHAIR="godone_council_chair";
    static final Factory<DivineMeeting> FACTORY=new Factory<>(DivineMeeting::new,DivineMeeting::read,null);
    static final TicketType<ChunkPos> WARM=TicketType.create("godone_divine_council",Comparator.comparingLong(ChunkPos::toLong),100);
    record Proxy(UUID id,boolean player){}
    record Seat(int office,String deity,Proxy proxy) {}
    final DivineOffices offices=new DivineOffices();
    final DivineInfluence influence=new DivineInfluence();
    final DivineRankBoard rankings=new DivineRankBoard();
    final Map<String,Integer> stableMain=new TreeMap<>();
    record ReturnSlot(Proxy proxy,ResourceKey<Level> dimension,Vec3 from,float yaw,float pitch,long after) {}
    final Map<UUID,ReturnSlot> returns=new HashMap<>();
    final TreeMap<String,Proxy> roster=new TreeMap<>();
    final TreeMap<String,UUID> candidates=new TreeMap<>();
    final Set<UUID> notified=new HashSet<>(), arrived=new HashSet<>();
    final List<Seat> agenda=new ArrayList<>();
    long due, retryHall;
    BlockPos hall, planned, previousFloatingHall;
    transient DivineGroundedHall groundMove;
    boolean failedRoom;
    final Map<String,ItemStack> icons=new HashMap<>();
    final Map<UUID,Integer> pendingSeats=new HashMap<>();
    long iconRevision=1, placedIconRevision;
    int layoutVersion=2;
    transient DivineGalleryConstruction galleryConstruction;
    static BlockState cloud(){return Gate.CLOUD_BLOCK.get().defaultBlockState();}
    static DivineMeeting get(MinecraftServer s){return s.overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_divine_meeting");}
    static boolean label(String s){return s!=null&&s.matches("[a-z][a-z0-9_-]{0,40}");}
    static long clock(MinecraftServer s){return s.overworld().getGameTime();}
    static boolean noticeBand(long due,long now){return due>now&&due-now<=NOTICE;}
    static boolean entryBand(long due,long now){return due>0&&now>=due&&now-due<=GRACE;}
    static BlockPos seat(BlockPos h,int i){return DivineGalleryAttendance.destination(h,i);}
    static boolean loaded(ServerLevel l,BlockPos p){return l.hasChunkAt(p);}
    static boolean standing(ServerLevel l,BlockPos p){
        return loaded(l,p)&&l.getWorldBorder().isWithinBounds(p)
          &&l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)
          &&l.getBlockState(p).getCollisionShape(l,p).isEmpty()
          &&l.getBlockState(p.above()).getCollisionShape(l,p.above()).isEmpty()
          &&l.getFluidState(p).isEmpty()&&l.getFluidState(p.above()).isEmpty();
    }
    static boolean validate(ServerLevel l,BlockPos p){return p!=null&&DivineGalleryConstruction.validate(l,p);}
    static BlockPos anchor(ServerLevel l,int attempt){
        var base=l.getSharedSpawnPos();
        int[] xs={1,0,-1,0,1,-1,-1,1};int[] zs={0,1,0,-1,1,1,-1,-1};
        int k=Math.floorMod(attempt,xs.length);
        int ring=1+Math.min(attempt/xs.length,3);
        // Relative to generated Heaven spawn and the actual downlink floor, not a save's exact coordinates.
        int y=Math.clamp(Gate.HEAVEN_FLOOR,l.getMinBuildHeight()+8,l.getMaxBuildHeight()-DivineGallery.HEIGHT-5);
        return new BlockPos((base.getX()>>4)*16+8+96*ring*xs[k],y,(base.getZ()>>4)*16+8+96*ring*zs[k]);
    }
    void prepare(ServerLevel l,long now){
        if(failedRoom)return;
        var h=hall!=null?hall:planned;
        if(h==null){h=anchor(l,0);planned=h;setDirty();}
        DivineGalleryConstruction.warm(l,h);
        if(layoutVersion>=4&&hall!=null&&validate(l,hall))return;
        if(galleryConstruction==null)galleryConstruction=new DivineGalleryConstruction(h,hall!=null&&layoutVersion==2,hall!=null&&layoutVersion==3);
        var observed=galleryConstruction.tick(l);
        if(observed==DivineGalleryConstruction.Progress.WORKING)return;
        if(observed==DivineGalleryConstruction.Progress.OBSTRUCTED){
            int step=0;while(step<24&&!anchor(l,step).equals(h))step++;
            if(hall!=null||step>=23){failedRoom=true;galleryConstruction=null;return;}
            planned=anchor(l,step+1);galleryConstruction=null;setDirty();return;
        }
        hall=h;planned=null;galleryConstruction=null;layoutVersion=4;
        placedIconRevision=0;setDirty();System.out.println("GODONE_DIVINE_GRAND_GALLERY_READY "+h+" capacity="+LIMIT);
    }
    void ensureIcons(ServerLevel l){
        if(layoutVersion<4||placedIconRevision==iconRevision||hall==null||!validate(l,hall))return;
        if(BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("realwalkers","seat_icon_plinth")).isEmpty())return;
        boolean complete=true;
        for(int i=0;i<DivineGallery.SPEAKER_RANKS;i++){
            var p=DivineGallery.mainIcon(hall,i);
            if(p==null)continue;
            if(!loaded(l,p)||!l.getBlockState(p.below()).is(Gate.CLOUD_BLOCK.get())){complete=false;continue;}
            var delta=seat(hall,i).subtract(p);
            var facing=Math.abs(delta.getX())>Math.abs(delta.getZ())?(delta.getX()>0?Direction.EAST:Direction.WEST):
                (delta.getZ()>0?Direction.SOUTH:Direction.NORTH);
            final int index=i;var id=stableMain.entrySet().stream().filter(x->x.getValue()==index).map(Map.Entry::getKey).findFirst().orElse(null);
            var graphic=id==null?ItemStack.EMPTY:icons.getOrDefault(id,ItemStack.EMPTY);
            if(!SeatIconPlinth.placeHall(l,p,facing,graphic)){complete=false;continue;}
        }
        if(complete){placedIconRevision=iconRevision;setDirty();System.out.println("GODONE_DIVINE_PLINTHS_LOCKED count="+DivineGallery.SPEAKER_RANKS+" revision="+iconRevision);}
    }
    static Entity resolve(MinecraftServer s,Proxy p){
        if(p.player)return s.getPlayerList().getPlayer(p.id);
        for(var l:s.getAllLevels())if(l.getEntity(p.id) instanceof Walker w)return w;
        return null;
    }
    void notify(MinecraftServer s,long now){
        long ticks=due-now;
        for(var u:candidates.values())if(!notified.contains(u)&&s.getPlayerList().getPlayer(u) instanceof ServerPlayer p
                &&DivineNoticePacket.send(p,ticks)){notified.add(u);setDirty();}
        for(var item:agenda){
            var q=item.proxy;
            if(notified.contains(q.id))continue;
            var e=resolve(s,q);
            if(e instanceof ServerPlayer p&&DivineNoticePacket.send(p,ticks)){notified.add(q.id);setDirty();}
            else if(e instanceof Walker w&&w.isAlive()){
                w.getPersistentData().putLong("GodoneDivineCouncilNotice",due);
                notified.add(q.id);setDirty();
            }
        }
    }
    @SubscribeEvent public static void reconnect(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        var s=p.getServer();var d=get(s);long now=clock(s);
        if(!noticeBand(d.due,now))return;
        var id=p.getUUID();
        if((d.candidates.containsValue(id)||d.agenda.stream().anyMatch(a->a.proxy.player&&a.proxy.id.equals(id)))
            &&DivineNoticePacket.send(p,d.due-now)){d.notified.add(id);d.setDirty();}
    }
    static boolean transferable(Entity e){
        return e!=null&&e.isAlive()&&!e.isSpectator()&&!e.isPassenger()&&!e.isVehicle()
            &&(!(e instanceof Walker w)||!w.isSleeping()&&!w.isLawfullyRestrained());
    }
    static boolean move(Entity e,ServerLevel to,Vec3 at,float yaw,float pitch){
        if(!(e.level() instanceof ServerLevel from)||!transferable(e))return false;
        if(from!=to&&!e.canChangeDimensions(from,to))return false;
        if(e instanceof ServerPlayer p){
            p.teleportTo(to,at.x,at.y,at.z,yaw,pitch);
            if(p.serverLevel()!=to||p.position().distanceToSqr(at)>1)return false;
            p.fallDistance=0;p.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if(e instanceof Walker w){
            w.getNavigation().stop();
            if(from==to){w.moveTo(at.x,at.y,at.z,yaw,pitch);w.setDeltaMovement(Vec3.ZERO);w.fallDistance=0;return true;}
            return w.changeDimension(new DimensionTransition(to,at,Vec3.ZERO,yaw,pitch,
                DimensionTransition.PLACE_PORTAL_TICKET.then(a->a.fallDistance=0)))!=null;
        }
        return false;
    }
    static boolean councilPassenger(Entity e){
        return e!=null&&e.getVehicle() instanceof ArmorStand a&&a.getTags().contains(CHAIR);
    }
    static void rise(Entity e){
        if(councilPassenger(e)){
            var seat=e.getVehicle();e.stopRiding();seat.discard();
        }
    }
    static boolean sit(ServerLevel l,BlockPos h,Entity e,Vec3 at){
        var a=new ArmorStand(l,at.x,at.y+.13,at.z);
        var marker=new CompoundTag();marker.putBoolean("Marker",true);marker.putBoolean("Invisible",true);
        marker.putBoolean("NoGravity",true);marker.putBoolean("Invulnerable",true);a.load(marker);
        a.setPos(at.x,at.y+.16,at.z);a.addTag(CHAIR);
        var d=Vec3.atCenterOf(h).subtract(at);
        float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));a.setYRot(yaw);e.setYRot(yaw);
        if(l.addFreshEntity(a)&&e.startRiding(a,true))return true;
        a.discard();return false;
    }
    static boolean unobstructed(ServerLevel l,Entity e,Vec3 at){
        var bounds=e.getBoundingBox().move(at.subtract(e.position()));
        return l.noCollision(e,bounds)&&l.getEntities(e,bounds,a->!a.isSpectator()).isEmpty();
    }
    void call(MinecraftServer s,ServerLevel heaven){
        if(layoutVersion<4||!validate(heaven,hall))return;
        int moves=0;
        // Before transferring the first player, retain the already-loaded origins of delegates
        // waiting for this bounded batch. Otherwise the last NPC unloads with the only player.
        var protectedOrigins=new HashSet<net.minecraft.core.GlobalPos>();
        for(var booked:agenda){
            var q=booked.proxy;
            if(arrived.contains(q.id)||returns.containsKey(q.id))continue;
            var actor=resolve(s,q);
            if(!(actor instanceof Walker)||!transferable(actor)||!(actor.level() instanceof ServerLevel origin)
                ||origin==heaven||!origin.hasChunkAt(actor.blockPosition()))continue;
            var cp=new ChunkPos(actor.blockPosition());
            if(protectedOrigins.size()>=32)break;
            if(protectedOrigins.add(net.minecraft.core.GlobalPos.of(origin.dimension(),cp.getMiddleBlockPosition(0))))
                origin.getChunkSource().addRegionTicket(WARM,cp,2,cp);
        }
        for(int i=0;i<agenda.size()&&moves<8;i++){
            var booked=agenda.get(i);
            int slot=booked.office;
            if(slot<0||slot>=LIMIT||"demon".equals(booked.deity))continue;
            var q=booked.proxy;
            if(arrived.contains(q.id)){
                var tries=pendingSeats.get(q.id);
                if(tries==null)continue;
                var actor=heaven.getEntity(q.id);var pos=Vec3.atBottomCenterOf(seat(hall,slot));
                if(actor!=null&&actor.distanceToSqr(pos)<2&&transferable(actor)
                        &&DivineGalleryAttendance.mount(heaven,hall,booked,actor)){
                    pendingSeats.remove(q.id);System.out.println("GODONE_DIVINE_SEATED deity="+booked.deity+" entity="+q.id+" after_retry");
                }else if(tries>=3)pendingSeats.remove(q.id);
                else pendingSeats.put(q.id,tries+1);
                continue;
            }
            if(returns.containsKey(q.id)||returns.size()>=LIMIT)continue;
            var e=resolve(s,q);
            if(!transferable(e)||!(e.level() instanceof ServerLevel from))continue;
            var dest=seat(hall,slot);var target=Vec3.atBottomCenterOf(dest);
            if(!DivineGalleryAttendance.available(heaven,hall,booked,e))continue;
            var origin=new ReturnSlot(q,from.dimension(),e.position(),e.getYRot(),e.getXRot(),due+SESSION);
            var look=DivineGalleryAttendance.focus(hall,slot);
            var toward=Vec3.atCenterOf(look).subtract(target);
            float face=(float)Math.toDegrees(Math.atan2(-toward.x,toward.z));
            if(!move(e,heaven,target,face,0))continue;
            var inHeaven=heaven.getEntity(q.id);
            boolean seated=inHeaven!=null&&DivineGalleryAttendance.mount(heaven,hall,booked,inHeaven);
            if(!seated)pendingSeats.put(q.id,0);
            if(inHeaven instanceof ServerPlayer p)DivineNoticePacket.send(p,0);
            moves++;returns.put(q.id,origin);arrived.add(q.id);setDirty();
            System.out.println("GODONE_DIVINE_"+(seated?"SEATED":"ARRIVED_UNSEATED")+" deity="+booked.deity+" entity="+q.id+" destination="+dest);
        }
    }
    void sendBack(MinecraftServer s,long now){
        int active=0;
        for(var i=returns.entrySet().iterator();i.hasNext();){
            var row=i.next();var slot=row.getValue();
            if(now<slot.after)continue;
            var e=resolve(s,slot.proxy);
            rise(e);
            if(!transferable(e))continue;
            if(!e.level().dimension().equals(Gate.HEAVEN)){
                // A delegate who already left Heaven is never yanked out of later play.
                i.remove();setDirty();continue;
            }
            if(active++>=4)break;
            var l=s.getLevel(slot.dimension);if(l==null)continue;
            var from=BlockPos.containing(slot.from);
            if(!loaded(l,from)){
                var cp=new ChunkPos(from);l.getChunkSource().addRegionTicket(WARM,cp,1,cp);continue;
            }
            Vec3 target=standing(l,from)&&unobstructed(l,e,slot.from)?slot.from:null;
            if(target==null){
                outer:for(int r=0;r<=4;r++)for(int y:new int[]{0,1,-1,2,-2})for(var dir:Direction.Plane.HORIZONTAL){
                    var q=from.relative(dir,r).above(y);var at=Vec3.atBottomCenterOf(q);
                    if(standing(l,q)&&unobstructed(l,e,at)){target=at;break outer;}
                }
            }
            if(target==null||!move(e,l,target,slot.yaw,slot.pitch))continue;
            if(e instanceof ServerPlayer p)p.sendSystemMessage(Component.literal("【神明代理人会议】会议结束，已返回。"));
            i.remove();setDirty();System.out.println("GODONE_DIVINE_RETURN entity="+slot.proxy.id+" destination="+target);
        }
    }
    static boolean bind(MinecraftServer s,String id,Entity e){
        var d=get(s);
        if(!d.influence.active(id)||!(e instanceof Walker||e instanceof ServerPlayer)||!e.isAlive()||e.isSpectator()
            ||(!d.roster.containsKey(id)&&d.roster.size()>=LIMIT)
            ||d.roster.entrySet().stream().anyMatch(a->!id.equals(a.getKey())&&a.getValue().id.equals(e.getUUID())))return false;
        d.roster.put(id,new Proxy(e.getUUID(),e instanceof ServerPlayer));d.setDirty();return true;
    }
    boolean schedule(long now,int minutes){
        if(due!=0||roster.isEmpty()||minutes<1||minutes>1440)return false;
        if(rankings.update(influence.scores(),influence::active))setDirty();
        var old=new TreeMap<>(stableMain);
        stableMain.entrySet().removeIf(e->!rankings.eligible(e.getKey())||e.getValue()<0||e.getValue()>=DivineGallery.SPEAKER_RANKS||e.getValue()==0&&!e.getKey().equals("angel"));
        if(influence.active("angel"))stableMain.put("angel",0);
        if(rankings.eligible("dragon")&&!stableMain.containsKey("dragon")&&!stableMain.containsValue(1))stableMain.put("dragon",1);
        for(var r:rankings.ranked()){
            if(stableMain.containsKey(r.deityId()))continue;
            for(int i=1;i<DivineGallery.SPEAKER_RANKS;i++)if(!stableMain.containsValue(i)){stableMain.put(r.deityId(),i);break;}
        }
        agenda.clear();
        stableMain.forEach((id,seat)->{var p=roster.get(id);if(p!=null)agenda.add(new Seat(seat,id,p));});
        int gallery=DivineGallery.SPEAKER_RANKS;
        for(var g:rankings.allRanked()){
            if(stableMain.containsKey(g.deityId())||gallery>=LIMIT)continue;
            var p=roster.get(g.deityId());if(p!=null)agenda.add(new Seat(gallery++,g.deityId(),p));
        }
        if(agenda.isEmpty())return false;
        agenda.sort(Comparator.comparingInt(Seat::office));
        if(!old.equals(stableMain)||placedIconRevision==0)iconRevision++;
        due=now+minutes*TICKS_PER_MINUTE;notified.clear();arrived.clear();failedRoom=false;setDirty();return true;
    }
    void clear(){
        due=0;agenda.clear();notified.clear();arrived.clear();pendingSeats.clear();failedRoom=false;setDirty();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()%5!=0)return;
        var d=get(s);long now=clock(s);
        if(!d.returns.isEmpty()&&s.getTickCount()%20==0)d.sendBack(s,now);
        if(d.due==0){
            var heaven=s.getLevel(Gate.HEAVEN);
            if(heaven!=null&&!s.getPlayerList().getPlayers().isEmpty()&&d.returns.isEmpty()
                &&(d.previousFloatingHall!=null||d.hall!=null&&d.layoutVersion==3&&d.hall.getY()>Gate.HEAVEN_FLOOR+8)){
                if(d.groundMove==null)d.groundMove=new DivineGroundedHall(d);
                d.groundMove.tick(heaven,d);
            } else if(heaven!=null&&d.hall!=null&&d.layoutVersion==3&&!d.failedRoom&&
                      !s.getPlayerList().getPlayers().isEmpty()&&d.returns.isEmpty()){
                d.prepare(heaven,now);
                if(d.layoutVersion==4)d.ensureIcons(heaven);
            }
            return;
        }
        if(now>=d.due+SESSION){d.clear();return;}
        var heaven=s.getLevel(Gate.HEAVEN);
        if(heaven==null)return;
        if(d.due-now<=PREWARM&&now<=d.due+GRACE)d.prepare(heaven,now);
        if(s.getTickCount()%20!=0)return;
        if(noticeBand(d.due,now))d.notify(s,now);
        if(d.hall!=null&&s.getTickCount()%100==0)d.ensureIcons(heaven);
        if(entryBand(d.due,now))d.call(s,heaven);
        if(d.hall!=null&&s.getTickCount()%200==0&&loaded(heaven,d.hall)){
            var h=d.hall;
            var bounds=new AABB(h.getX()-RADIUS,h.getY(),h.getZ()-RADIUS,h.getX()+RADIUS+1,h.getY()+4,h.getZ()+RADIUS+1);
            for(var chair:heaven.getEntitiesOfClass(ArmorStand.class,bounds,a->a.getTags().contains(CHAIR)&&!a.isVehicle()))chair.discard();
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=Commands.literal("godone_meeting").requires(c->c.hasPermission(2));
        root.then(Commands.literal("office").then(Commands.argument("number",IntegerArgumentType.integer(4,36))
          .then(Commands.argument("deity",StringArgumentType.word()).executes(c->{
            var d=get(c.getSource().getServer());
            if(!d.offices.assign(IntegerArgumentType.getInteger(c,"number")-1,StringArgumentType.getString(c,"deity"))){
                c.getSource().sendFailure(Component.literal("神位编号和神明身份不得重复，也不能改动前三个固定神位。"));return 0;
            }
            d.setDirty();c.getSource().sendSuccess(()->Component.literal("已绑定真实神明 ID 与保留神位。"),true);return 1;
        }))));
        var influenceArgument=Commands.argument("deity",StringArgumentType.word()).then(
            Commands.argument("strength",IntegerArgumentType.integer(0,100)).then(Commands.argument("renown",IntegerArgumentType.integer(0,100)).executes(c->{
                var d=get(c.getSource().getServer());var id=StringArgumentType.getString(c,"deity");
                if(!d.influence.assess(id,IntegerArgumentType.getInteger(c,"strength"),IntegerArgumentType.getInteger(c,"renown")))return 0;
                d.rankings.update(d.influence.scores(),d.influence::active);d.setDirty();
                c.getSource().sendSuccess(()->Component.literal("已保存正式神明的实力与公认影响数据；通过的真实议案自动计入。"),false);return 1;
            })));
        root.then(Commands.literal("influence").then(influenceArgument));
        root.then(Commands.literal("ranking").executes(c->{
            var d=get(c.getSource().getServer());d.rankings.update(d.influence.scores(),d.influence::active);d.setDirty();
            var ordered=d.rankings.ranked();
            c.getSource().sendSuccess(()->Component.literal("首席天使固定，五席按实力、影响与已通过议案计分。"),false);
            for(int i=0;i<ordered.size();i++){var r=ordered.get(i);var n=i+1;c.getSource().sendSuccess(()->Component.literal(n+"  "+r.deityId()+" · "+r.score()),false);}
            return 1;
        }));
        root.then(Commands.literal("proxy").then(Commands.argument("deity",StringArgumentType.word())
           .then(Commands.argument("person",EntityArgument.entity()).executes(c->{
            if(!bind(c.getSource().getServer(),StringArgumentType.getString(c,"deity"),EntityArgument.getEntity(c,"person"))){
                c.getSource().sendFailure(Component.literal("须选择已登记且未封存的神位和真实玩家／居民；一个代理不能占多个神位。"));return 0;
            }
            c.getSource().sendSuccess(()->Component.literal("代理已登记；不改动已排定会议的名单。"),true);return 1;
        }))));
        root.then(Commands.literal("candidate").then(Commands.argument("deity",StringArgumentType.word())
           .then(Commands.argument("player",EntityArgument.player()).executes(c->{
            var s=c.getSource().getServer();var d=get(s);String id=StringArgumentType.getString(c,"deity");
            if(!d.influence.active(id)||d.candidates.size()>=LIMIT&&!d.candidates.containsKey(id))return 0;
            d.candidates.put(id,EntityArgument.getPlayer(c,"player").getUUID());d.setDirty();
            c.getSource().sendSuccess(()->Component.literal("神明候选人将收到会前提醒；只有正式代理占用席位。"),true);return 1;
        }))));
        root.then(Commands.literal("icon").then(Commands.argument("deity",StringArgumentType.word()).executes(c->{
            var p=c.getSource().getPlayerOrException();var d=get(p.getServer());var id=StringArgumentType.getString(c,"deity");
            if(!d.influence.active(id))return 0;
            var held=p.getMainHandItem();
            if(held.isEmpty())d.icons.remove(id);else d.icons.put(id,held.copyWithCount(1));
            d.iconRevision++;d.setDirty();
            var heaven=p.getServer().getLevel(Gate.HEAVEN);if(heaven!=null)d.ensureIcons(heaven);
            c.getSource().sendSuccess(()->Component.literal(held.isEmpty()?"该神位不再显示图标。":"已用主手真实物品登记该神位图标。"),true);return 1;
        })));
        root.then(Commands.literal("schedule").then(Commands.argument("minutes",IntegerArgumentType.integer(1,1440)).executes(c->{
            var s=c.getSource().getServer();var d=get(s);int wait=IntegerArgumentType.getInteger(c,"minutes");
            if(s.getLevel(Gate.HEAVEN)==null||!d.schedule(clock(s),wait)){
                c.getSource().sendFailure(Component.literal("需有天界、真实代理名单，且当前没有已排会议。"));return 0;
            }
            if(wait==1)d.notify(s,clock(s));
            c.getSource().sendSuccess(()->Component.literal("已排定 "+wait+" 分钟后开会；最后一分钟显示顶部挂牌。"),false);return 1;
        })));
        root.then(Commands.literal("status").executes(c->{
            var d=get(c.getSource().getServer());
            c.getSource().sendSuccess(()->Component.literal("代理 "+d.roster.size()+"｜议厅 "+(d.hall==null?"未启用":"已登记")
                +"｜会议 "+(d.due==0?"未排定":d.due<=clock(c.getSource().getServer())?"进行中":(Math.max(0,d.due-clock(c.getSource().getServer()))+19)/20+" 秒后")+"｜已入席 "+d.arrived.size()),false);return 1;
        }));
        root.then(Commands.literal("cancel").executes(c->{
            var s=c.getSource().getServer();var d=get(s);long now=clock(s);
            d.returns.replaceAll((id,r)->new ReturnSlot(r.proxy,r.dimension,r.from,r.yaw,r.pitch,now));
            for(var id:d.notified){var p=s.getPlayerList().getPlayer(id);if(p!=null)DivineNoticePacket.send(p,0);}
            d.clear();c.getSource().sendSuccess(()->Component.literal("会议已取消。"),false);return 1;
        }));
        e.getDispatcher().register(root);
    }
    static DivineMeeting read(CompoundTag n,HolderLookup.Provider ignored){
        var d=new DivineMeeting();d.offices.load(n);d.influence.load(n);d.rankings.load(n,d.influence::active);
        d.layoutVersion=Math.max(2,n.getInt("LayoutVersion"));d.due=n.getLong("Due");
        for(var raw:n.getList("StableMain",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)raw;var id=row.getString("Deity");int i=row.getInt("Seat");
            if(d.influence.active(id)&&i>=0&&i<DivineGallery.SPEAKER_RANKS&&(i!=0||id.equals("angel"))&&!d.stableMain.containsValue(i))d.stableMain.put(id,i);
        }
        d.iconRevision=Math.max(1,n.getLong("IconRevision"));d.placedIconRevision=n.getLong("PlacedIconRevision");
        for(var raw:n.getList("Icons",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)raw;var id=row.getString("Deity");
            if(!d.influence.active(id)||ignored==null)continue;
            var item=ItemStack.parseOptional(ignored,row.getCompound("Graphic"));
            if(!item.isEmpty())d.icons.put(id,item.copyWithCount(1));
        }
        if(n.contains("Hall")&&n.getInt("LayoutVersion")>=2)d.hall=BlockPos.of(n.getLong("Hall"));
        if(n.contains("PreviousFloatingHall"))d.previousFloatingHall=BlockPos.of(n.getLong("PreviousFloatingHall"));
        if(n.contains("Planned")&&n.getInt("LayoutVersion")>=2)d.planned=BlockPos.of(n.getLong("Planned"));
        for(var raw:n.getList("Proxies",Tag.TAG_COMPOUND)){
            var x=(CompoundTag)raw;var id=x.getString("Deity");
            if(d.roster.size()<LIMIT&&d.influence.active(id)&&x.hasUUID("Person"))d.roster.put(id,new Proxy(x.getUUID("Person"),x.getBoolean("Player")));
        }
        for(var raw:n.getList("Candidates",Tag.TAG_COMPOUND)){
            var x=(CompoundTag)raw;var id=x.getString("Deity");
            if(d.candidates.size()<LIMIT&&d.influence.active(id)&&x.hasUUID("Person"))d.candidates.put(id,x.getUUID("Person"));
        }
        for(var raw:n.getList("Agenda",Tag.TAG_COMPOUND)){
            var x=(CompoundTag)raw;var id=x.getString("Deity");
            int originalSeat=x.contains("Seat")?x.getInt("Seat"):d.offices.usable(id);
            final int seat=d.layoutVersion==3&&originalSeat>=6?originalSeat+DivineGallery.SPEAKER_RANKS-6:originalSeat;
            if(d.agenda.size()<LIMIT&&seat>=0&&seat<LIMIT&&d.influence.active(id)&&x.hasUUID("Person")
                &&d.agenda.stream().noneMatch(a->a.office==seat||a.proxy.id.equals(x.getUUID("Person"))))
                d.agenda.add(new Seat(seat,id,new Proxy(x.getUUID("Person"),x.getBoolean("Player"))));
        }
        for(var raw:n.getList("Notified",Tag.TAG_INT_ARRAY))if(d.notified.size()<2*LIMIT)try{d.notified.add(NbtUtils.loadUUID(raw));}catch(IllegalArgumentException ignored2){}
        for(var raw:n.getList("Arrived",Tag.TAG_INT_ARRAY))if(d.arrived.size()<LIMIT)try{d.arrived.add(NbtUtils.loadUUID(raw));}catch(IllegalArgumentException ignored2){}
        for(var raw:n.getList("Returns",Tag.TAG_COMPOUND)){
            var x=(CompoundTag)raw;
            var key=ResourceLocation.tryParse(x.getString("Dim"));
            var from=new Vec3(x.getDouble("X"),x.getDouble("Y"),x.getDouble("Z"));
            if(d.returns.size()>=LIMIT||key==null||!x.hasUUID("Person")||
                !Double.isFinite(from.x)||!Double.isFinite(from.y)||!Double.isFinite(from.z))continue;
            var proxy=new Proxy(x.getUUID("Person"),x.getBoolean("Player"));
            d.returns.put(proxy.id,new ReturnSlot(proxy,ResourceKey.create(Registries.DIMENSION,key),from,x.getFloat("Yaw"),x.getFloat("Pitch"),x.getLong("After")));
        }
        return d;
    }
    static CompoundTag entry(String id,Proxy q){
        var n=new CompoundTag();n.putString("Deity",id);n.putUUID("Person",q.id);n.putBoolean("Player",q.player);return n;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
        n.putInt("LayoutVersion",layoutVersion);influence.save(n);rankings.save(n);
        var mains=new ListTag();stableMain.forEach((id,i)->{var row=new CompoundTag();row.putString("Deity",id);row.putInt("Seat",i);mains.add(row);});
        n.put("StableMain",mains);n.putLong("IconRevision",iconRevision);n.putLong("PlacedIconRevision",placedIconRevision);
        var symbols=new ListTag();if(ignored!=null)icons.forEach((id,graphic)->{
            var row=new CompoundTag();row.putString("Deity",id);row.put("Graphic",graphic.saveOptional(ignored));symbols.add(row);
        });n.put("Icons",symbols);offices.save(n);n.putLong("Due",due);if(hall!=null)n.putLong("Hall",hall.asLong());if(planned!=null)n.putLong("Planned",planned.asLong());
        if(previousFloatingHall!=null)n.putLong("PreviousFloatingHall",previousFloatingHall.asLong());
        var a=new ListTag();roster.forEach((id,p)->a.add(entry(id,p)));n.put("Proxies",a);
        var b=new ListTag();candidates.forEach((id,u)->b.add(entry(id,new Proxy(u,true))));n.put("Candidates",b);
        var c=new ListTag();agenda.forEach(s->{var row=entry(s.deity,s.proxy);row.putInt("Seat",s.office);c.add(row);});n.put("Agenda",c);
        var q=new ListTag();notified.forEach(u->q.add(NbtUtils.createUUID(u)));n.put("Notified",q);
        var r=new ListTag();arrived.forEach(u->r.add(NbtUtils.createUUID(u)));n.put("Arrived",r);
        var pending=new ListTag();returns.forEach((id,v)->{
            var t=new CompoundTag();t.putUUID("Person",id);t.putBoolean("Player",v.proxy.player);t.putString("Dim",v.dimension.location().toString());
            t.putDouble("X",v.from.x);t.putDouble("Y",v.from.y);t.putDouble("Z",v.from.z);t.putFloat("Yaw",v.yaw);t.putFloat("Pitch",v.pitch);
            t.putLong("After",v.after);pending.add(t);
        });n.put("Returns",pending);
        return n;
    }
}
