package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.io.BufferedWriter;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Staged roadworks: bounds every cut/fill, never excavates water or existing structures. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengIntercityRoad {
    private static final String MODE=System.getProperty("realwalkers.intercityRoad","");
    private static final boolean REVIEW=MODE.equals("review"),PILOT=MODE.equals("pilot")||REVIEW,REPAIR=Set.of("repair","repair2","repair3","repair4","repair5").contains(MODE);
    private static final boolean RESUME=Boolean.getBoolean("realwalkers.intercityRoadResume");
    private static final Path RESUME_INPUT=Path.of("planning/intercity-road-full-resume.tsv");
    private static final Path ARM=Path.of(".intercity-road-"+MODE);
    private static final Path PLAN=Path.of("planning/intercity-road-"+MODE+".tsv");
    private static final Path AUDIT=Path.of("evidence/intercity-road-"+MODE+"-audit.tsv");
    private static final Path DONE=Path.of("evidence/intercity-road-"+(REVIEW?"pilot":MODE)+"-proof.txt");
    private static final TicketType<ChunkPos> PIN=TicketType.create("intercity_road",Comparator.comparingLong(ChunkPos::toLong));
    private static final Set<String> SOIL=Set.of("grass_block","dirt","coarse_dirt","stone","andesite","granite","diorite","tuff","sand","gravel","mud","clay","moss_block","rooted_dirt","podzol","calcite","dripstone_block","sandstone");
    private static final Set<String> HERBS=Set.of("short_grass","tall_grass","fern","large_fern","dandelion","poppy","azure_bluet","oxeye_daisy","cornflower","blue_orchid","allium","lilac","rose_bush","peony","sunflower","pink_petals","brown_mushroom","red_mushroom","dead_bush","snow");
    private record Row(int x,int z,int floor2,boolean border,boolean wetDeck,boolean owned){
        int baseY(){return Math.floorDiv(floor2,2);}
        int topBlock(){return baseY()+Math.floorMod(floor2,2);}
        double surface(){return 1+floor2/2.0;}
    }
    private record Update(BlockPos p,BlockState old,BlockState newState){}
    private static Row[] rows;
    private static BufferedWriter journal;
    private static int i,placed,used,rejected,idle,passes,examined;
    private static long retryAfter,lastPinnedTick;
    private static int savedAt;
    private static final List<Row> deferred=new ArrayList<>();
    private static final Set<Long> protectedRoadFootprint=new HashSet<>();
    private static ChunkPos current;
    private static boolean done;
    private static ServerPlayer view;
    private static Vec3 old;
    private static float yaw,pitch;
    private static long initialClock,initialGame;
    private static boolean startedView,restored;
    private static net.minecraft.world.level.GameType oldMode;
    private static boolean oldFlying,oldMayFly,oldInvulnerable;
    private static String name(BlockState s){return BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();}
    private static boolean soil(BlockState s){String n=name(s);return n.startsWith("minecraft:")&&SOIL.contains(n.substring(10));}
    private static boolean plant(BlockState s){
        String n=name(s);
        return n.startsWith("minecraft:")&&(HERBS.contains(n.substring(10))||REPAIR&&(
            s.is(net.minecraft.tags.BlockTags.LEAVES)||s.is(Blocks.VINE)||s.is(Blocks.LILY_PAD)||
            s.is(Blocks.SUGAR_CANE)||s.is(Blocks.ORANGE_TULIP)||s.is(Blocks.PINK_TULIP)||
            s.is(Blocks.RED_TULIP)||s.is(Blocks.WHITE_TULIP)));
    }
    private static boolean paving(BlockState s){return s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.POLISHED_ANDESITE_SLAB)||s.is(Blocks.TUFF_BRICKS)||s.is(Blocks.TUFF_BRICK_SLAB);}
    private static void unpin(ServerLevel l){if(current!=null)l.getChunkSource().removeRegionTicket(PIN,current,2,current);current=null;}
    private static void prepare() throws Exception {
        if(Files.exists(AUDIT)||Files.exists(DONE)||Files.size(PLAN)>1_000_000L)throw new IllegalStateException("Protect prior construction audit");
        if(!PILOT&&!Files.readString(Path.of("evidence/intercity-road-pilot-proof.txt")).startsWith("VERIFIED"))throw new IllegalStateException("pilot must pass before expansion");
        if(REPAIR&&!Files.isRegularFile(Path.of("evidence/intercity-road-full-proof.txt")))throw new IllegalStateException("finish the existing road pass first");
        var groups=new LinkedHashMap<Long,List<Row>>();
        var unique=new HashSet<Long>();
        var known=new HashSet<Long>();
        var prior=new ArrayList<String>();
        if(RESUME&&!PILOT){
            for(String line:Files.readAllLines(RESUME_INPUT)){
                var a=line.split("\t");
                if(a.length!=6||!a[4].equals("verified"))throw new IllegalArgumentException("invalid independently checked prefix");
                long key=new BlockPos(Integer.parseInt(a[0]),0,Integer.parseInt(a[1])).asLong();
                if(!known.add(key))throw new IllegalArgumentException("duplicate verified prefix");
                prior.add(line);
            }
        }
        for(String line:Files.readAllLines(PLAN)){
            var c=line.split("\t"); if(c.length!=(REPAIR?6:4))throw new IllegalArgumentException("bad route row");
            int x=Integer.parseInt(c[0]),z=Integer.parseInt(c[1]),y=Integer.parseInt(c[2]),edge=Integer.parseInt(c[3]);
            if(x<-8678||x>-4077||z<12150||z>12864||y<156||y>(REPAIR?300:288)||edge<0||edge>1||
               (PILOT&&(x<-4091||x>-4085||z<12467||z>12511))||
                !unique.add(new BlockPos(x,0,z).asLong()))throw new IllegalArgumentException("road bounds "+line);
            long key=new BlockPos(x,0,z).asLong();
            protectedRoadFootprint.add(key);
            if(known.remove(key))continue;
            groups.computeIfAbsent(ChunkPos.asLong(x>>4,z>>4),k->new ArrayList<>()).add(new Row(x,z,y,edge==1,REPAIR&&c[4].equals("1"),REPAIR&&c[5].equals("1")));
        }
        if(PILOT?(unique.size()<300||unique.size()>330):REPAIR?(unique.isEmpty()||unique.size()>19000):(unique.size()<32000||unique.size()>36500))throw new IllegalArgumentException("road column count "+unique.size());
        if(!known.isEmpty())throw new IllegalArgumentException("verified prefix contains cells off the route");
        rows=groups.values().stream().flatMap(List::stream).toArray(Row[]::new);
        placed=examined=savedAt=prior.size();
        journal=Files.newBufferedWriter(AUDIT,StandardOpenOption.CREATE_NEW);
        journal.write("x\tz\tfloor2\tborder\toutcome\tchanges\n");
        for(String line:prior)journal.write(line+"\n");
        journal.flush();
    }
    private static int place(ServerLevel l,Row r){
        int x=r.x,z=r.z,top=r.topBlock(),base=r.baseY();
        boolean wetDeck=r.wetDeck;
        if(REPAIR&&!wetDeck)for(int y=top-5;y<top;y++)
            if(l.getFluidState(new BlockPos(x,y,z)).is(net.minecraft.tags.FluidTags.WATER)){wetDeck=true;break;}
        int ground=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        if(ground>top+3||ground<base-4)return -1;
        var animals=l.getEntitiesOfClass(LivingEntity.class,new AABB(x,Math.min(base,ground),z,x+1,top+4,z+1));
        if(!animals.isEmpty()){
            for(var e:animals)if(e instanceof Mob m&&(m instanceof Sheep||m instanceof Cow||m instanceof Pig||m instanceof Chicken)
                &&!m.hasCustomName()&&!m.isLeashed()&&!m.isPassenger()&&!m.isVehicle())guideAside(l,m);
            if(!l.getEntitiesOfClass(LivingEntity.class,new AABB(x,Math.min(base,ground),z,x+1,top+4,z+1)).isEmpty())return -2;
        }
        var support=new BlockPos(x,Math.min(ground,base)-1,z);
        var footing=l.getBlockState(support);
        if(!wetDeck&&((!soil(footing)&&!paving(footing)&&!footing.is(Blocks.TUFF))||!footing.getFluidState().isEmpty()))return -3;
        var edits=new ArrayList<Update>();
        boolean slab=top!=base;
        BlockState pavement=(r.border?(slab?Blocks.TUFF_BRICK_SLAB:Blocks.TUFF_BRICKS):
                                         (slab?Blocks.POLISHED_ANDESITE_SLAB:Blocks.POLISHED_ANDESITE)).defaultBlockState();
        for(int y=Math.min(ground,base);y<=top+4;y++){
            var p=new BlockPos(x,y,z);var old=l.getBlockState(p);
            if(old.hasBlockEntity())return -4;
            if(!old.getFluidState().isEmpty()){
                if(wetDeck&&y<top&&old.getFluidState().is(net.minecraft.tags.FluidTags.WATER))continue;
                return -4;
            }
            if(wetDeck&&y<top)continue; // keep the river and bottom untouched
            if(!old.isAir()&&!soil(old)&&!paving(old)&&!plant(old))return -5;
            if(y>top&&paving(old)&&!r.owned)return -5;
            var next=y==top?pavement:y>top?Blocks.AIR.defaultBlockState():soil(old)||paving(old)?old:Blocks.TUFF.defaultBlockState();
            if(!old.equals(next))edits.add(new Update(p,old,next));
        }
        int applied=0;
        for(var e:edits){
            l.setBlock(e.p,e.newState,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            if(!l.getBlockState(e.p).equals(e.newState)){
                for(int j=applied;j>=0;j--){
                    var u=edits.get(j);
                    l.setBlock(u.p,u.old,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                }
                return -6;
            }
            applied++;
        }
        return applied;
    }
    private static void guideAside(ServerLevel level,Mob m){
        boolean finalSafetyMove=PILOT&&passes>=2;
        if(!finalSafetyMove&&!m.getNavigation().isDone())return;
        int x=m.getBlockX(),z=m.getBlockZ();
        for(int dx:new int[]{-5,5,-6,6,-8,8})for(int dz:new int[]{0,-4,4,-7,7}){
            int a=x+dx,b=z+dz;
            if(protectedRoadFootprint.contains(new BlockPos(a,0,b).asLong())||level.getChunkSource().getChunkNow(a>>4,b>>4)==null)continue;
            int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,a,b);
            var p=new BlockPos(a,y,b);
            if(!soil(level.getBlockState(p.below()))||!level.getFluidState(p.below()).isEmpty()||
                !level.getFluidState(p).isEmpty()||Math.abs(y-m.getY())>3)continue;
            if(finalSafetyMove){
                var box=m.getBoundingBox().move(a+.5-m.getX(),y-m.getY(),b+.5-m.getZ());
                if(!level.noCollision(m,box)||!level.getEntitiesOfClass(LivingEntity.class,box,other->other!=m).isEmpty()||
                    !level.getBlockState(p).isAir()&&!plant(level.getBlockState(p)))continue;
                m.getNavigation().stop();
                m.teleportTo(a+.5,y,b+.5);
                LogUtils.getLogger().info("INTERCITY_ROAD guided wild {} onto safe grass outside the pilot strip",BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()));
                return;
            }
            if(m.getNavigation().moveTo(a+.5,y,b+.5,1.0))return;
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(!PILOT&&!REPAIR&&!MODE.equals("full"))return;
        var s=e.getServer();var l=s.overworld();
        if(s.getPlayerCount()!=1||s.isDedicatedServer()||l.getSeed()!=162601||s.getTickCount()<140||
           !"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(REVIEW){
                if(Files.isRegularFile(DONE)&&Files.readString(DONE).startsWith("VERIFIED"))view(s.getPlayerList().getPlayers().getFirst(),l);
                return;
            }
            if(done){if(PILOT&&rejected==0)view(s.getPlayerList().getPlayers().getFirst(),l);return;}
            if(!Files.isRegularFile(ARM)){if(i>0)finish(s,l,false);return;}
            if(rows==null){prepare();LogUtils.getLogger().info("INTERCITY_ROAD {} begin: {} columns",MODE,rows.length);}
            if(s.getTickCount()<retryAfter||(s.getCurrentSmoothedTickTime()>140&&!PILOT))return;
            for(int n=0;n<(PILOT?30:16)&&i<rows.length;n++){
                var r=rows[i];var c=new ChunkPos(r.x>>4,r.z>>4);
                if(!c.equals(current)){
                    if(!PILOT&&s.getTickCount()-lastPinnedTick<8)return;
                    unpin(l);current=c;idle=0;l.getChunkSource().addRegionTicket(PIN,c,2,c);lastPinnedTick=s.getTickCount();
                }
                if(l.getChunkSource().getChunkNow(c.x,c.z)==null){if(++idle>1800)finish(s,l,false);return;}
                int result=place(l,r);
                if(result==-2&&passes<3){deferred.add(r);i++;continue;}
                examined++;
                if(result<0)rejected++;else{placed++;used+=result;}
                journal.write(r.x+"\t"+r.z+"\t"+r.floor2+"\t"+(r.border?1:0)+"\t"+(result<0?"protected_"+result:"verified")+"\t"+Math.max(0,result)+"\n");
                i++;
            }
            if(i%120<30)journal.flush();
            if(!PILOT&&examined-savedAt>=2000){
                journal.flush();
                s.saveEverything(true,true,true);
                savedAt=examined;
                LogUtils.getLogger().info("INTERCITY_ROAD saved checkpoint: {} columns, {} obstacles kept",placed,rejected);
            }
            if(i==rows.length){
                if(!deferred.isEmpty()){
                    rows=deferred.toArray(Row[]::new);
                    deferred.clear();i=0;passes++;retryAfter=s.getTickCount()+100L;unpin(l);
                }else finish(s,l,true);
            }
        }catch(Exception ex){unpin(l);done=true;try{if(journal!=null)journal.close();}catch(Exception ignored){}
            LogUtils.getLogger().error("INTERCITY_ROAD stopped safely mode={} examined={}",MODE,i,ex);}
    }
    private static void finish(net.minecraft.server.MinecraftServer s,ServerLevel l,boolean all) throws Exception{
        unpin(l);done=true;if(journal!=null)journal.close();
        s.saveEverything(true,true,true);
        String status=all&&rejected==0?"VERIFIED":all?"PARTIAL":"STOPPED";
        Files.writeString(DONE,status+" "+MODE+" columns="+placed+" edits="+used+" protected="+rejected+" examined="+examined+"\n",StandardOpenOption.CREATE_NEW);
        LogUtils.getLogger().info("INTERCITY_ROAD {} {} columns={} edits={} protected={}",status,MODE,placed,used,rejected);
    }
    private static void view(ServerPlayer p,ServerLevel l) throws Exception{
        if(restored)return;
        if(!startedView&&Files.isRegularFile(Path.of(".intercity-road-pilot-show"))){
            if(p.isPassenger()||!p.isAlive())return;
            view=p; old=p.position(); yaw=p.getYRot();pitch=p.getXRot();oldMode=p.gameMode.getGameModeForPlayer();
            var ab=p.getAbilities();oldFlying=ab.flying;oldMayFly=ab.mayfly;oldInvulnerable=ab.invulnerable;
            initialClock=l.getDayTime();initialGame=l.getGameTime();l.setDayTime(4000);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.connection.teleport(-4087.5,96,12468.5,0,12);
            startedView=true;return;
        }
        if(startedView&&!restored&&p.onGround()&&p.getZ()>=12504&&p.getZ()<=12514&&Math.abs(p.getX()+4087.5)<.7
           && !Files.exists(Path.of("evidence/intercity-road-pilot-walked.txt")))
            Files.writeString(Path.of("evidence/intercity-road-pilot-walked.txt"),
                "Native player input crossed at least 35 blocks; final position "+p.position()+" mode="+p.gameMode.getGameModeForPlayer()+"\n",
                StandardOpenOption.CREATE_NEW);
        if(startedView&&Files.exists(Path.of(".intercity-road-pilot-stop")))restore(l);
        if(startedView&&!restored&&p.onGround()&&Math.abs(p.getZ()-12468.5)<1&& !Files.exists(Path.of(".intercity-road-pilot-ready")))
            Files.writeString(Path.of(".intercity-road-pilot-ready"),"standing at approach\n",StandardOpenOption.CREATE_NEW);
    }
    private static void restore(ServerLevel l){
        if(view!=null&&old!=null&&!restored){
            view.setGameMode(oldMode);
            var ab=view.getAbilities();ab.flying=oldFlying;ab.mayfly=oldMayFly;ab.invulnerable=oldInvulnerable;view.onUpdateAbilities();
            view.connection.teleport(old.x,old.y,old.z,yaw,pitch);
            l.setDayTime(initialClock+Math.max(0,l.getGameTime()-initialGame));restored=true;
        }
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class NativeClose {
        @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event){
            if((PILOT||REPAIR||MODE.equals("full"))&&Files.isRegularFile(DONE)&&Files.isRegularFile(Path.of(".intercity-road-close-"+MODE)))
                net.minecraft.client.Minecraft.getInstance().stop();
        }
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent e){
        var l=e.getServer().overworld();unpin(l);restore(l);
    }
}
