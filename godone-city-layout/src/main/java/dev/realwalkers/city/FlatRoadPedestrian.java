package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import dev.realwalkers.cart.GodoneHandcart;
import dev.realwalkers.cart.HandcartGeometry;
import dev.realwalkers.cart.HandcartRegistry;
import dev.realwalkers.city.FlatRoadTrafficIntent.Mode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Godone autonomous human NPCs. World-native navigation, never moved by a capture or a replay. */
public final class FlatRoadPedestrian extends PathfinderMob {
    public static final String FLAG="godone.flatRoadPedestrians";
    private static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,"godone");
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>,EntityType<FlatRoadPedestrian>> TYPE=
        TYPES.register("road_pedestrian",()->EntityType.Builder.<FlatRoadPedestrian>of(FlatRoadPedestrian::new,MobCategory.CREATURE)
            .sized(.60f,1.8f).eyeHeight(1.62f).clientTrackingRange(10).updateInterval(2).build("godone:road_pedestrian"));
    private static final EntityDataAccessor<Integer> PROFILE=SynchedEntityData.defineId(FlatRoadPedestrian.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> APPEARANCE=SynchedEntityData.defineId(FlatRoadPedestrian.class,EntityDataSerializers.BYTE);
    private static Route route;
    private static RoadRainShelter dailyShelters=RoadRainShelter.NONE;
    private final RoadRainShelter.Session dailyShelter=new RoadRainShelter.Session();
    private static FlatRoadFrequencyModel walkingFrequency;
    private static final int WALK_WINDOW_TICKS=1200;
    private static final Mode[] MODES={Mode.WALK,Mode.HANDCART_PUSH,Mode.HANDCART_PULL};
    private static final boolean ENABLE_CARTS=Boolean.getBoolean("godone.flatTrafficHandcarts");
    private static final boolean ENABLE_DISPATCH=ENABLE_CARTS||Boolean.getBoolean("godone.flatTrafficDispatch");
    private static Set<Mode> enabledModes(){
        return ENABLE_CARTS&&BuiltInRegistries.ENTITY_TYPE.getOptional(HandcartRegistry.ID).isPresent()
            ?Set.of(MODES):Set.of(Mode.WALK);
    }
    private UUID assignedCartId;
    private Mode travelMode=Mode.WALK;
    private int cartBlockedTicks;
    private static final List<FlatRoadPedestrian> TRAFFIC_QA=new ArrayList<>();
    private static final List<GodoneHandcart> TRAFFIC_QA_CARTS=new ArrayList<>();
    private static final Map<UUID,Double> TRAFFIC_QA_START=new HashMap<>();
    private static long trafficQaExpires;
    private int direction, walkedCheck, reachedGate,positionSamples; private double lastLoggedZ=Double.NaN;
    private static final int REST_WALK_BLOCKS=180;
    private double travelDistance, lastTravelZ=Double.NaN;
    private int restTicks, pullAsideTicks, settledTicks;
    private BlockPos restTarget;
    private long nextGreeting;
    private boolean qaActor, qaRestAfterGreeting;
    private double qaRestEndZ=Double.NaN;
    private static final List<FlatRoadPedestrian> QA=new ArrayList<>();
    private static long qaExpires;
    public FlatRoadPedestrian(EntityType<? extends PathfinderMob> type,Level world){super(type,world);}
    public RoadNpcPlayerProfile playerProfile(){return RoadNpcPlayerProfile.at(skinIndex());}
    public RoadNpcPlayerProfile.Sex npcSex(){return playerProfile().resolveSex(entityData.get(APPEARANCE));}
    public boolean femaleAppearance(){return npcSex()==RoadNpcPlayerProfile.Sex.FEMALE;}
    public void setAppearanceOverride(byte override){entityData.set(APPEARANCE,RoadNpcPlayerProfile.normalize(override));}
    public int skinIndex(){return entityData.get(PROFILE);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(PROFILE,0);b.define(APPEARANCE,(byte)0);}
    @Override public void addAdditionalSaveData(CompoundTag t){super.addAdditionalSaveData(t);t.putInt("GodoneRoadProfile",skinIndex());t.putByte("GodoneRoadAppearanceV2",entityData.get(APPEARANCE));t.putInt("GodoneRoadDirection",direction);t.putDouble("GodoneRoadFatigue",travelDistance);t.putLong("GodoneRoadNextGreeting",nextGreeting);
        if(assignedCartId!=null){t.putUUID("GodoneRoadCart",assignedCartId);t.putInt("GodoneRoadTransport",travelMode.ordinal());}
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);setAppearanceOverride(t.contains("GodoneRoadAppearanceV2",net.minecraft.nbt.Tag.TAG_BYTE)
            ?t.getByte("GodoneRoadAppearanceV2"):(t.getBoolean("GodoneRoadFemaleAppearance")?RoadNpcPlayerProfile.FEMALE:RoadNpcPlayerProfile.AUTO));entityData.set(PROFILE,t.getInt("GodoneRoadProfile"));direction=t.getInt("GodoneRoadDirection")<0?-1:1;
        travelDistance=Math.max(0,Math.min(REST_WALK_BLOCKS,t.getDouble("GodoneRoadFatigue")));
        nextGreeting=t.getLong("GodoneRoadNextGreeting");
        if(t.hasUUID("GodoneRoadCart")){
            int choice=t.getInt("GodoneRoadTransport");
            if(choice==Mode.HANDCART_PUSH.ordinal()||choice==Mode.HANDCART_PULL.ordinal()){
                travelMode=Mode.values()[choice];assignedCartId=t.getUUID("GodoneRoadCart");
            }
        }
    }
    @Override public boolean shouldBeSaved(){return !qaActor&&super.shouldBeSaved();}
    @Override public boolean save(CompoundTag tag){return !qaActor&&super.save(tag);}
    @Override public boolean removeWhenFarAway(double distance){return false;}

    public static void register(IEventBus bus){
        TYPES.register(bus);
        bus.addListener(FlatRoadPedestrian::attributes);
        var events=NeoForge.EVENT_BUS;
        events.addListener(FlatRoadPedestrian::registerAppearanceCommand);
        events.addListener(FlatRoadPedestrian::start);
        events.addListener(FlatRoadPedestrian::tickPair);
        events.addListener(FlatRoadPedestrian::stop);
    }
    private static void registerAppearanceCommand(net.neoforged.neoforge.event.RegisterCommandsEvent event){
        var target=net.minecraft.commands.Commands.argument("target",net.minecraft.commands.arguments.EntityArgument.entity());
        for(var entry:java.util.Map.of("female",RoadNpcPlayerProfile.FEMALE,"male",RoadNpcPlayerProfile.MALE,"default",RoadNpcPlayerProfile.MALE,"auto",RoadNpcPlayerProfile.AUTO).entrySet()){
            target.then(net.minecraft.commands.Commands.literal(entry.getKey()).executes(ctx->{
                var entity=net.minecraft.commands.arguments.EntityArgument.getEntity(ctx,"target");
                if(!(entity instanceof FlatRoadPedestrian npc)){
                    ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("Target must be a Godone road NPC."));
                    return 0;
                }
                npc.setAppearanceOverride(entry.getValue());
                ctx.getSource().sendSuccess(()->net.minecraft.network.chat.Component.literal("Godone NPC appearance: "+entry.getKey()),false);
                return 1;
            }));
        }
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("godone_npc_appearance").requires(src->src.hasPermission(2)).then(target));
    }

    private static void attributes(EntityAttributeCreationEvent e){
        e.put(TYPE.get(),Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED,.25)
            .add(Attributes.FOLLOW_RANGE,24).add(Attributes.MAX_HEALTH,20).build());
    }
    private record Route(ServerLevel level,int floor,int south,int north){
        int lane(int z,int identity){
            boolean positive=(identity&1)==0;
            if(Math.abs(z)>1920)return positive?1:-1;
            int drift=((Math.floorDiv(z+(positive?13:32),43)&1)==0?0:1);
            return FlatTradeRoadGeometry.centerX(z)+(positive?2+drift:-2-drift);
        }
        int cartLane(int z,int identity){return FlatTradeRoadGeometry.centerX(z)+((identity&1)==0?0:-1);}
        boolean cartGround(int x,int z){return accessible(x-1,z)&&accessible(x,z)&&accessible(x+1,z);}
        boolean accessible(int x,int z){
            if(z<north||z>south||Math.abs(x-FlatTradeRoadGeometry.centerX(z))>4)return false;
            var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
            if(chunk==null)return false;
            var p=new BlockPos(x,floor,z);
            var block=chunk.getBlockState(p);
            return (block.is(Blocks.COARSE_DIRT)||block.is(Blocks.DIRT_PATH)||block.is(Blocks.STONE_BRICKS))&&
                chunk.getBlockState(p.above()).isAir()&&chunk.getBlockState(p.above(2)).isAir();
        }
    }
    private static boolean canonical(MinecraftServer server){
        try {
            var expected=java.nio.file.Path.of("saves","AeronauticsDev").toAbsolutePath().normalize();
            var actual=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return actual.equals(expected)&&actual.toRealPath().equals(expected);
        }catch(java.io.IOException|SecurityException ex){return false;}
    }
    private static UUID stableId(ServerLevel level,int profile){
        return UUID.nameUUIDFromBytes((level.getSeed()+":godone:flat-road:"+profile).getBytes(StandardCharsets.UTF_8));
    }
    private static void start(ServerStartedEvent e){
        route=null;dailyShelters=RoadRainShelter.NONE;
        if("false".equalsIgnoreCase(System.getProperty(FLAG)))return;
        var s=e.getServer();var l=s.overworld();
        if(s.isDedicatedServer()||!canonical(s)||
            !(l.getChunkSource().getGenerator() instanceof FlatLevelSource flat))return;
        try{
            var d=s.getWorldPath(LevelResource.ROOT).resolve("data");
            var enabled=d.resolve("godone-flat-pedestrians-enabled-v1.flag");
            if(!Boolean.getBoolean(FLAG)&&!Files.isRegularFile(enabled))return;
            var header=Files.readAllLines(d.resolve("godone-flat-trade-road-v1.tsv"));
            var villages=Files.readAllLines(d.resolve("godone-flat-villages-v1.tsv"));
            if(header.size()!=2||villages.size()!=3)throw new IllegalArgumentException("missing saved gate-to-gate road");
            var road=header.get(1).split("\\t");var a=villages.get(1).split("\\t");var b=villages.get(2).split("\\t");
            int south=Integer.parseInt(a[5]),north=Integer.parseInt(b[5]);
            if(!a[0].equals("qicheng")||!b[0].equals("mechanical")||south-north!=3950||
                Integer.parseInt(road[0])!=south-north||Integer.parseInt(road[2])<11||Integer.parseInt(road[5])<480||
                Integer.parseInt(road[6])<51_000)throw new IllegalArgumentException("saved road not fully verified");
            int floor=l.getMinBuildHeight()+flat.settings().getLayers().size()-1;
            if(floor+1!=Integer.parseInt(a[3])||floor+1!=Integer.parseInt(b[3]))throw new IllegalArgumentException("road elevation mismatch");
            if(!Files.isRegularFile(enabled))Files.writeString(enabled,"on\n",java.nio.file.StandardOpenOption.CREATE_NEW);
            route=new Route(l,floor,south,north);
            try {
                dailyShelters=RoadRainShelter.read(d.resolve("godone-road-shelters-v1.tsv"),floor+1,north,south,FlatTradeRoadGeometry::centerX);
            }catch(java.io.IOException invalid){
                LogUtils.getLogger().warn("Godone NPC rain shelters disabled: {}",invalid.getMessage());
            }
            walkingFrequency=new FlatRoadFrequencyModel(l.getSeed(),WALK_WINDOW_TICKS,2,Map.of(
                Mode.WALK,new FlatRoadFrequencyModel.Rate(.85,.45,2,true),
                Mode.HANDCART_PUSH,new FlatRoadFrequencyModel.Rate(.30,.43,1,true),
                Mode.HANDCART_PULL,new FlatRoadFrequencyModel.Rate(.38,.44,1,true)));
            LogUtils.getLogger().info("GODONE_NPC_ROAD_REGISTERED from_z={} to_z={} distance={} forced_chunks=0",south,north,south-north);
        }catch(Exception ex){LogUtils.getLogger().warn("GODONE_NPC_ROAD_REFUSED",ex);}
    }
    private static void stop(ServerStoppingEvent e){ QA.forEach(FlatRoadPedestrian::discard);QA.clear();clearTrafficQa();route=null;walkingFrequency=null; }
    private static void qaTick(String proof,Route r){
        if(!proof.matches("/tmp/[A-Za-z0-9._-]+"))return;
        if(!QA.isEmpty()&&r.level.getGameTime()>qaExpires){
            QA.forEach(FlatRoadPedestrian::discard);QA.clear();
            LogUtils.getLogger().info("GODONE_TRAVEL_QA_TIMED_OUT");
        }
        var dir=java.nio.file.Path.of(proof);
        var request=dir.resolve("road-social-qa.request");
        if(!QA.isEmpty()||!Files.isRegularFile(request)||!Files.isRegularFile(dir.resolve("npc-renderer-ready.trigger")))return;
        var viewer=r.level.players().stream().filter(p->p.isAlive()&&Math.abs(p.getBlockZ())<1750&&
            Math.abs(p.getX()-FlatTradeRoadGeometry.centerX(p.getBlockZ()))<25).findFirst().orElse(null);
        if(viewer==null)return;
        try{
            for(int i=0;i<2;i++){
                int z=viewer.getBlockZ()+(i==0?12:-12),x=r.lane(z,i);
                if(!r.accessible(x,z))return;
            }
            Files.move(request,dir.resolve("road-social-qa.started"));
            for(int i=0;i<2;i++){
                int z=viewer.getBlockZ()+(i==0?12:-12),x=r.lane(z,i);
                var n=TYPE.get().create(r.level);
                if(n==null)throw new IllegalStateException("no QA npc");
                n.qaActor=true;n.qaRestAfterGreeting=i==0;n.entityData.set(PROFILE,i);
                n.direction=i==0?-1:1;
                n.setCustomName(net.minecraft.network.chat.Component.literal(i==0?"QA Kai":"QA Noor"));
                n.setCustomNameVisible(true);
                n.moveTo(x+.5,r.floor+1,z+.5,i==0?180:0,0);
                if(!r.level.noCollision(n)||!r.level.addFreshEntity(n))throw new IllegalStateException("QA location occupied");
                QA.add(n);
            }
            qaExpires=r.level.getGameTime()+1100;
            LogUtils.getLogger().info("GODONE_TRAVEL_QA_PAIR temporary=true save=false native_navigation=true moved_original_npcs=false");
        }catch(Exception ex){QA.forEach(FlatRoadPedestrian::discard);QA.clear();LogUtils.getLogger().warn("GODONE_TRAVEL_QA_REFUSED",ex);}
    }
    private static void tickPair(ServerTickEvent.Post event){
        if(route==null||event.getServer().getTickCount()%40!=0)return;
        // QA waits for the actual local renderer, rather than testing unseen movement
        // during resource/JEI bootstrap. Ordinary cloud/player launches never take this branch.
        var proof=System.getProperty("godone.flatRoadPedestrians.proof","");
        if(proof.matches("/tmp/[A-Za-z0-9._-]+")&&Files.isRegularFile(java.nio.file.Path.of(proof,"flat-pedestrian-shot.request"))
            &&!Files.isRegularFile(java.nio.file.Path.of(proof,"npc-renderer-ready.trigger")))return;
        var s=event.getServer();var r=route;var l=r.level;
        qaTick(proof,r);
        trafficQaTick(proof,r);
        // A single pair per save. They materialize only once, at a player-observed
        // stretch with all real blocks available; afterwards vanilla stores them in chunks.
        var saved=l.getDataStorage().computeIfAbsent(PairState.FACTORY,"godone_flat_pedestrians_v1");
        if((saved.mask&3)==3){
            restoreVerifiedPair(proof,r);
            if(walkingFrequency==null)return;
            var window=walkingFrequency.at(l.getGameTime(),enabledModes());
            if(saved.walkWindow!=window.ordinal()){
                if(saved.walkWindow!=Long.MIN_VALUE)
                    LogUtils.getLogger().info("GODONE_TRAFFIC_WINDOW_CLOSED ordinal={} ticks={} actual_walk={} actual_push={} actual_pull={}",
                        saved.walkWindow,WALK_WINDOW_TICKS,saved.departures[0],saved.departures[1],saved.departures[2]);
                saved.walkWindow=window.ordinal();Arrays.fill(saved.departures,0);saved.setDirty();
                LogUtils.getLogger().info("GODONE_TRAFFIC_WINDOW_OPEN ordinal={} ticks={} planned_counts={} loaded_walkers={}",
                    window.ordinal(),WALK_WINDOW_TICKS,window.planned(),java.util.stream.IntStream.range(0,4)
                        .filter(i->l.getEntity(stableId(l,i)) instanceof FlatRoadPedestrian).count());
            }
            if(ENABLE_DISPATCH)maybeDepartFromVillages(r,saved,window);
            return;
        }
        for(ServerPlayer viewer:s.getPlayerList().getPlayers()){
            int center=viewer.getBlockZ();
            if(viewer.serverLevel()!=l||center<r.north+24||center>r.south-24||
                Math.abs(viewer.getX()-FlatTradeRoadGeometry.centerX(center))>35)continue;
            for(int i=0;i<2;i++){
                if((saved.mask&(1<<i))!=0)continue;
                int z=center+(i==0?15:-15),x=r.lane(z,i);
                if(!r.accessible(x,z))continue;
                var id=stableId(l,i);
                if(l.getEntity(id) instanceof FlatRoadPedestrian){
                    saved.mask|=1<<i;saved.setDirty();continue;
                }
                var npc=TYPE.get().create(l);
                if(npc==null)continue;
                npc.setUUID(id);npc.entityData.set(PROFILE,i);npc.direction=i==0?-1:1;
                npc.setPersistenceRequired();npc.moveTo(x+.5,r.floor+1,z+.5,i==0?180:0,0);
                if(l.noCollision(npc)&&l.addFreshEntity(npc)){
                    saved.mask|=1<<i;saved.setDirty();
                    LogUtils.getLogger().info("GODONE_NPC_ROAD_SPAWN id={} x={} z={} direction={} native=true",i,x,z,npc.direction);
                }
            }
            return;
        }
    }
    private static void maybeDepartFromVillages(Route r,PairState saved,FlatRoadFrequencyModel.Window window){
        int used=Arrays.stream(saved.departures).sum();
        if(used>=2)return;
        long now=r.level.getDayTime(),time=Math.floorMod(now,24000);
        for(int i=2;i<=3;i++){
            if((saved.mask&(1<<i))!=0)continue;
            int opens=1200+Math.floorMod(Objects.hash(r.level.getSeed(),i,Math.floorDiv(now,24000)),1800);
            if(i==3)opens+=4800;
            if(time<opens||time>=opens+1500)continue;
            int z=i==2?r.south-25:r.north+25;
            int lane=r.lane(z,i);
            if(r.level.players().stream().noneMatch(v->v.isAlive()&&v.distanceToSqr(lane+.5,r.floor+1,z+.5)<55*55))continue;
            // Qicheng loads grain; mechanical village returns its now empty handcart.
            Mode preferred=i==2?Mode.HANDCART_PULL:Mode.HANDCART_PUSH;
            Mode chosen=saved.departures[preferred.ordinal()]<window.planned().get(preferred)?preferred:Mode.WALK;
            if(saved.departures[chosen.ordinal()]>=window.planned().get(chosen))continue;
            int x=chosen==Mode.WALK?lane:r.cartLane(z,i);
            var id=stableId(r.level,i);
            if(r.level.getEntity(id) instanceof FlatRoadPedestrian){saved.mask|=1<<i;saved.setDirty();continue;}
            var npc=createTrafficActor(r,i,i==2?-1:1,x,z,chosen,false,id);
            if(npc==null)continue;
            saved.mask|=1<<i;saved.departures[chosen.ordinal()]++;saved.setDirty();
            LogUtils.getLogger().info("GODONE_NPC_ROAD_VILLAGE_DEPARTURE profile={} village={} day_tick={} window={} mode={} actual={} planned_limit={}",
                i,i==2?"qicheng":"mechanical",time,window.ordinal(),chosen,saved.departures[chosen.ordinal()],window.planned().get(chosen));
            return; // Never dispatch a cluster at once.
        }
    }
    private static FlatRoadPedestrian createTrafficActor(Route r,int profile,int dir,int x,int z,Mode mode,boolean qa,UUID id){
        if(!r.accessible(x,z))return null;
        var l=r.level;
        var n=TYPE.get().create(l);
        if(n==null)return null;
        n.qaActor=qa;n.entityData.set(PROFILE,profile);n.direction=dir;
        if(id!=null)n.setUUID(id);
        if(qa){n.setCustomName(net.minecraft.network.chat.Component.literal("QA "+mode));n.setCustomNameVisible(true);}
        else n.setPersistenceRequired();
        float yaw=dir<0?180:0;
        n.moveTo(x+.5,r.floor+1,z+.5,yaw,0);
        if(!l.noCollision(n)||!l.addFreshEntity(n))return null;
        if(mode==Mode.WALK)return n;
        var spawn=BuiltInRegistries.ENTITY_TYPE.getOptional(HandcartRegistry.ID).orElse(null);
        var vehicle=spawn==null?null:spawn.create(l);
        var a=mode==Mode.HANDCART_PULL?HandcartGeometry.Mode.PULL:HandcartGeometry.Mode.PUSH;
        double cartZ=z+.5-dir*a.stance*HandcartGeometry.STANCE;
        // Actual block envelope plus no local carts; no force-loading or terrain correction.
        var box=new net.minecraft.world.phys.AABB(x-1,r.floor,z-9,x+2,r.floor+4,z+9);
        if(!(vehicle instanceof GodoneHandcart c)||!r.cartGround(x,(int)Math.floor(cartZ))||
            !l.getEntitiesOfClass(GodoneHandcart.class,box).isEmpty()){n.discard();return null;}
        c.moveTo(x+.5,r.floor+1,cartZ,yaw,0);
        if(qa)c.addTag("godone-traffic-qa");
        if(mode==Mode.HANDCART_PULL&&!c.loadTradeCargo(new ItemStack(Items.WHEAT,13))){n.discard();return null;}
        if(!l.noCollision(c)||!l.addFreshEntity(c)||!c.grabHandle(n,a)){c.discard();n.discard();return null;}
        n.assignedCartId=c.getUUID();n.travelMode=mode;
        if(qa){TRAFFIC_QA_CARTS.add(c);TRAFFIC_QA_START.put(c.getUUID(),c.getZ());}
        return n;
    }
    private static void clearTrafficQa(){
        TRAFFIC_QA_CARTS.forEach(GodoneHandcart::discard);TRAFFIC_QA_CARTS.clear();
        TRAFFIC_QA.forEach(FlatRoadPedestrian::discard);TRAFFIC_QA.clear();TRAFFIC_QA_START.clear();
    }
    private static void trafficQaTick(String proof,Route r){
        if(!proof.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var dir=java.nio.file.Path.of(proof);
        if(!TRAFFIC_QA.isEmpty()){
            if(r.level.getGameTime()>trafficQaExpires){clearTrafficQa();LogUtils.getLogger().warn("GODONE_TRAFFIC_MIXED_TIMEOUT");return;}
            var walker=TRAFFIC_QA.getFirst();
            double walk=Math.abs(walker.getZ()-TRAFFIC_QA_START.get(walker.getUUID()));
            double push=Math.abs(TRAFFIC_QA_CARTS.get(0).getZ()-TRAFFIC_QA_START.get(TRAFFIC_QA_CARTS.get(0).getUUID()));
            double pull=Math.abs(TRAFFIC_QA_CARTS.get(1).getZ()-TRAFFIC_QA_START.get(TRAFFIC_QA_CARTS.get(1).getUUID()));
            if(walk<4||push<1||pull<1||TRAFFIC_QA_CARTS.get(0).modeId()!=2||
                TRAFFIC_QA_CARTS.get(1).modeId()!=1||TRAFFIC_QA_CARTS.get(1).cargoAmount()!=13)return;
            LogUtils.getLogger().info("GODONE_TRAFFIC_MIXED_NATIVE_WALK_PUSH_PULL walk={} pushed={} pulled={} cargo={} walking_type=godone:road_pedestrian original_actors_untouched=true",
                walk,push,pull,TRAFFIC_QA_CARTS.get(1).cargoAmount());
            try{Files.writeString(dir.resolve("traffic-motion-frame.request"),"render-only");}
            catch(java.io.IOException problem){LogUtils.getLogger().warn("GODONE_TRAFFIC_MIXED_CAPTURE_REQUEST_FAILED",problem);}
            return;
        }
        var req=dir.resolve("mixed-traffic-qa.request");
        if(!Files.isRegularFile(req)||!Files.isRegularFile(dir.resolve("npc-renderer-ready.trigger")))return;
        var viewer=r.level.players().stream().filter(v->v.isAlive()&&Math.abs(v.getBlockZ())<1750&&
            Math.abs(v.getX()-FlatTradeRoadGeometry.centerX(v.getBlockZ()))<32).findFirst().orElse(null);
        if(viewer==null)return;
        try{
            Files.move(req,dir.resolve("mixed-traffic-qa.started"));
            int center=viewer.getBlockZ();
            int[] spots={center-11,center-5,center+7};
            // Test on the same already-built road, not on a separate grass fixture.
            for(int i=0;i<3;i++){
                int z=spots[i],x=i==0?r.lane(z,1):r.cartLane(z,0);
                var actor=createTrafficActor(r,i==0?1:0,1,x,z,MODES[i],true,null);
                if(actor==null)throw new IllegalStateException("road-side loaded footprint unavailable for "+MODES[i]);
                TRAFFIC_QA.add(actor);TRAFFIC_QA_START.put(actor.getUUID(),actor.getZ());
            }
            trafficQaExpires=r.level.getGameTime()+450;
        }catch(Exception bad){clearTrafficQa();LogUtils.getLogger().warn("GODONE_TRAFFIC_MIXED_REFUSED",bad);}
    }
    private void greetApproaching(Route r){
        long time=r.level.getGameTime();
        if(time<nextGreeting||!onGround())return;
        for(var other:r.level.getEntitiesOfClass(FlatRoadPedestrian.class,getBoundingBox().inflate(5,2,6))){
            double dz=other.getZ()-getZ();
            if(other==this||!other.onGround()||other.restTarget!=null||other.restTicks>0||
                other.qaActor!=qaActor||other.distanceToSqr(this)>5.5*5.5||
                other.direction!=-direction||dz*direction<=0||time<other.nextGreeting||!hasLineOfSight(other))continue;
            nextGreeting=time+1000;other.nextGreeting=time+1000;
            getLookControl().setLookAt(other,27,20);other.getLookControl().setLookAt(this,27,20);
            for(var p:r.level.players())if(p.distanceToSqr(this)<18*18)
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("<"+playerProfile().name()+"> 你好，路上顺利！"));
            if(qaRestAfterGreeting)travelDistance=REST_WALK_BLOCKS-1;
            if(other.qaRestAfterGreeting)other.travelDistance=REST_WALK_BLOCKS-1;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_GREETING first={} second={} facing=true gap={} paused_navigation=false qa={}",skinIndex(),other.skinIndex(),distanceTo(other),qaActor);
            return;
        }
    }
    /** Called every server tick while pulling aside; the slower trip planner can skip across a small target. */
    private boolean tickRest(Route r){
        if(restTicks>0){
            getNavigation().stop();
            if(--restTicks>0)return true;
            if(qaActor)qaRestEndZ=getZ();
            LogUtils.getLogger().info("GODONE_NPC_ROAD_REST_END profile={} tick={} qa={}",skinIndex(),tickCount,qaActor);
            return false;
        }
        if(restTarget==null)return false;
        if(!r.accessible(restTarget.getX(),restTarget.getZ())||--pullAsideTicks<=0){
            getNavigation().stop();
            restTarget=null;travelDistance=REST_WALK_BLOCKS-45;settledTicks=0;
            return false;
        }
        double center=FlatTradeRoadGeometry.centerX(getBlockZ())+.5;
        double side=((skinIndex()&1)==0?1:-1)*(getX()-center);
        boolean shoulder=side>=3.55&&side<4.95&&Math.abs(restTarget.getZ()+.5-getZ())<=2.25&&
            Math.abs(getY()-restTarget.getY())<.35&&onGround()&&r.accessible(getBlockX(),getBlockZ());
        if(!shoulder){settledTicks=0;return true;}
        getNavigation().stop();
        if(getDeltaMovement().horizontalDistanceSqr()>.0036){settledTicks=0;return true;}
        if(++settledTicks<3)return true;
        restTarget=null;travelDistance=0;settledTicks=0;restTicks=85+getRandom().nextInt(55);
        LogUtils.getLogger().info("GODONE_NPC_ROAD_REST_BEGIN profile={} tick={} rest_ticks={} center_gap={} settled=true qa={}",
            skinIndex(),tickCount,restTicks,side,qaActor);
        return true;
    }
    private boolean handleRest(Route r){
        double speed=Double.isNaN(lastTravelZ)?0:Math.abs(getZ()-lastTravelZ);
        travelDistance=Math.min(REST_WALK_BLOCKS,travelDistance+Math.min(speed,4));
        if(travelDistance<REST_WALK_BLOCKS||!onGround())return false;
        for(int ahead:new int[]{4,7,10}){
            int z=getBlockZ()+direction*ahead;
            if(z<r.north+35||z>r.south-35)continue;
            int x=FlatTradeRoadGeometry.centerX(z)+((skinIndex()&1)==0?4:-4);
            if(!r.accessible(x,z)||!r.level.getEntitiesOfClass(FlatRoadPedestrian.class,
                new net.minecraft.world.phys.AABB(x-1,r.floor,z-1,x+2,r.floor+3,z+2),n->n!=this).isEmpty())continue;
            if(getNavigation().moveTo(x+.5,r.floor+1,z+.5,.80)){
                restTarget=new BlockPos(x,r.floor+1,z);pullAsideTicks=210;settledTicks=0;return true;
            }
        }
        travelDistance=REST_WALK_BLOCKS-25;
        return false;
    }
    private static void restoreVerifiedPair(String proof,Route r){
        if(!proof.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var file=java.nio.file.Path.of(proof,"restore-verified-pair.tsv");
        if(!Files.isRegularFile(file))return;
        try{
            // Explicit admin recovery only, after a complete saved-entity scan. This can
            // restore the two original profiles, not respawn arbitrary NPCs after death.
            var lines=Files.readAllLines(file);
            if(lines.size()!=2)throw new IllegalArgumentException("require two original recorded profiles");
            var occupied=new boolean[2];
            var ids=new UUID[2];int[] xs=new int[2],zs=new int[2];
            for(String line:lines){
                var p=line.strip().split("\\s+");
                if(p.length!=4)throw new IllegalArgumentException("invalid recovery row");
                int i=Integer.parseInt(p[0]);var uid=UUID.fromString(p[1]);
                if(i<0||i>1||occupied[i]||!uid.equals(stableId(r.level,i)))
                    throw new IllegalArgumentException("recovery UUID does not identify the original NPC");
                occupied[i]=true;ids[i]=uid;xs[i]=Integer.parseInt(p[2]);zs[i]=Integer.parseInt(p[3]);
                if(!r.accessible(xs[i],zs[i]))return;
                if(r.level.players().stream().noneMatch(v->v.distanceToSqr(xs[i]+.5,r.floor+1,zs[i]+.5)<35*35))
                    return;
            }
            for(int i=0;i<2;i++){
                var old=r.level.getEntity(ids[i]);
                if(old instanceof FlatRoadPedestrian)continue;
                if(old!=null)throw new IllegalStateException("UUID already in use");
                var npc=TYPE.get().create(r.level);
                if(npc==null)throw new IllegalStateException("cannot recreate original NPC");
                npc.setUUID(ids[i]);npc.entityData.set(PROFILE,i);npc.direction=i==0?-1:1;
                npc.setPersistenceRequired();npc.moveTo(xs[i]+.5,r.floor+1,zs[i]+.5,i==0?180:0,0);
                if(!r.level.noCollision(npc)||!r.level.addFreshEntity(npc))return;
                LogUtils.getLogger().info("GODONE_NPC_ROAD_ID_RECOVERED id={} old_uuid={} new_uuid={} same_skin_index={}",i,ids[i],ids[i],i);
            }
            if(!r.level.getServer().saveEverything(false,true,true))
                throw new java.io.IOException("native save did not accept recovered entities");
            Files.move(file,file.resolveSibling("restore-verified-pair.applied.tsv"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LogUtils.getLogger().info("GODONE_NPC_ROAD_ID_RECOVERY_SAVED only_original_pair=true");
        }catch(Exception e){
            try{Files.move(file,file.resolveSibling("restore-verified-pair.refused.tsv"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
            catch(java.io.IOException ignored){}
            LogUtils.getLogger().warn("GODONE_NPC_ROAD_ID_RECOVERY_REFUSED",e);
        }
    }
    // A marked horse trip uses the actual horse's native navigation, not the NPC's.
    @Override public boolean canControlVehicle(){return !FlatHorseTraffic.ownsMotion(this)&&super.canControlVehicle();}
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        if(RoadPatrol.drives(this)){dailyShelter.reset();return;}
        if(isPassenger()){dailyShelter.reset();getNavigation().stop();return;}
        var r=route;
        if(r==null||level()!=r.level){getNavigation().stop();return;}
        if(r.level.players().stream().noneMatch(p->p.isAlive()&&p.distanceToSqr(this)<72*72)){
            if(!getNavigation().isDone())getNavigation().stop();
            lastTravelZ=Double.NaN;
            restTarget=null;dailyShelter.reset();
            return;
        }
        if(assignedCartId!=null){dailyShelter.reset();tickNativeCart(r);return;}
        if(!qaActor&&restTarget==null&&restTicks==0&&dailyShelter.tick(dailyShelters,r.level,this)){lastTravelZ=getZ();return;}
        if(tickRest(r)){lastTravelZ=getZ();return;}
        if(++walkedCheck%17!=0)return;
        boolean resting=handleRest(r);
        lastTravelZ=getZ();
        if(resting)return;
        greetApproaching(r);
        if(qaActor&&!Double.isNaN(qaRestEndZ)&&Math.abs(getZ()-qaRestEndZ)>3){
            LogUtils.getLogger().info("GODONE_TRAVEL_QA_RESUMED distance={} on_ground={} tick={}",Math.abs(getZ()-qaRestEndZ),onGround(),tickCount);
            QA.forEach(FlatRoadPedestrian::discard);QA.clear();
            var proof=System.getProperty("godone.flatRoadPedestrians.proof","");
            if(proof.matches("/tmp/[A-Za-z0-9._-]+"))try{Files.writeString(java.nio.file.Path.of(proof,"stop-flat-pedestrians.request"),"QA verified\n");}
            catch(java.io.IOException ex){LogUtils.getLogger().warn("GODONE_TRAVEL_QA_STOP_FAILED",ex);}
            return;
        }
        int z=getBlockZ(),id=skinIndex();
        if(direction==0)direction=(id&1)==0?-1:1;
        if(z<=r.north+1&&direction<0||z>=r.south-1&&direction>0){
            direction=-direction;reachedGate++;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_GATE id={} z={} trips={}",id,z,reachedGate);
        }
        if(Double.isNaN(lastLoggedZ)||Math.abs(getZ()-lastLoggedZ)>=(positionSamples<=1?2:12)){
            lastLoggedZ=getZ();positionSamples++;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_PROGRESS id={} uuid={} tick={} x={} y={} z={} on_ground={} direction={} native_navigation=true",
                id,getUUID(),tickCount,getX(),getY(),getZ(),onGround(),direction);
        }
        for(int look:new int[]{8,5,3,1}){
            int goal=Math.max(r.north,Math.min(r.south,z+direction*look)),x=r.lane(goal,id);
            if(r.accessible(x,goal)&&getNavigation().moveTo(x+.5,r.floor+1,goal+.5,1.0))return;
        }
        getNavigation().stop();
    }
    private void tickNativeCart(Route r){
        var e=r.level.getEntity(assignedCartId);
        if(!(e instanceof GodoneHandcart c)||!c.isAlive()){getNavigation().stop();return;}
        var mode=travelMode==Mode.HANDCART_PULL?HandcartGeometry.Mode.PULL:HandcartGeometry.Mode.PUSH;
        if(!getUUID().equals(c.currentOperator())){
            if(c.currentOperator()!=null||!c.grabHandle(this,mode)){getNavigation().stop();return;}
        }
        if(c.wasCollisionLimited()){
            getNavigation().stop();cartBlockedTicks=14;return;
        }
        if(cartBlockedTicks>0){cartBlockedTicks--;return;}
        if(tickCount%7!=0)return;
        int z=getBlockZ();
        if(z<=r.north+4&&direction<0||z>=r.south-4&&direction>0){
            // Do not turn an attached cart through its operator; park at the destination for now.
            c.releaseHandle(this);getNavigation().stop();assignedCartId=null;travelMode=Mode.WALK;
            direction=-direction;return;
        }
        float heading=direction<0?180:0;
        setYRot(heading);setYHeadRot(heading);
        for(int look:new int[]{7,4,2}){
            int goal=z+direction*look, x=r.cartLane(goal,skinIndex());
            if(r.cartGround(x,goal)&&getNavigation().moveTo(x+.5,r.floor+1,goal+.5,.75))return;
        }
        getNavigation().stop();
    }
    private static final class PairState extends net.minecraft.world.level.saveddata.SavedData{
        private static final Factory<PairState> FACTORY=new Factory<>(PairState::new,(tag,provider)->{
            var r=new PairState();
            r.mask=tag.getInt("Mask");
            if(tag.contains("WalkWindow"))r.walkWindow=tag.getLong("WalkWindow");
            int[] values=tag.getIntArray("TrafficDepartures");
            for(int i=0;i<Math.min(values.length,r.departures.length);i++)r.departures[i]=Math.max(0,Math.min(2,values[i]));
            return r;
        },null);
        int mask;
        final int[] departures=new int[MODES.length];
        long walkWindow=Long.MIN_VALUE;
        @Override public CompoundTag save(CompoundTag t,net.minecraft.core.HolderLookup.Provider p){
            t.putInt("Mask",mask);t.putLong("WalkWindow",walkWindow);t.putIntArray("TrafficDepartures",departures);return t;
        }
    }
}
