package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Dormant prototype. Faith selection uses existing Overworld settlements instead. */
public final class GodoneOriginFounding {
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final TicketType<Long> SEARCH=TicketType.create("godone_founding_probe",Long::compare);
    private static final Map<MinecraftServer,Attempt> ACTIVE=new WeakHashMap<>();
    private static final Map<MinecraftServer,Set<String>> DONE=new WeakHashMap<>();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private record Palette(Block floor,Block wall,Block corner,Block roof,Block door,Block bed,Block glass){}
    private record House(Map<BlockPos,BlockState> blocks,BlockPos bed,BlockPos entry,AABB volume){}
    private static final class Attempt{
        ChunkPos hold;long added,retry;int scan;
        void clear(ServerLevel l){
            if(hold!=null){l.getChunkSource().removeRegionTicket(SEARCH,hold,0,hold.toLong());hold=null;}
        }
        void ticket(ServerLevel l,ChunkPos p,long now){
            clear(l);hold=p;added=now;l.getChunkSource().addRegionTicket(SEARCH,p,0,p.toLong());
        }
    }
    private GodoneOriginFounding(){}
    private static Palette palette(String f){
        return switch(f){
            case "villager"->new Palette(Blocks.OAK_PLANKS,Blocks.OAK_PLANKS,Blocks.STRIPPED_OAK_LOG,Blocks.SPRUCE_PLANKS,Blocks.OAK_DOOR,Blocks.WHITE_BED,Blocks.GLASS);
            case "mechanical"->new Palette(Blocks.POLISHED_ANDESITE,Blocks.TUFF_BRICKS,Blocks.POLISHED_DEEPSLATE,Blocks.DEEPSLATE_BRICKS,Blocks.DARK_OAK_DOOR,Blocks.GRAY_BED,Blocks.GRAY_STAINED_GLASS);
            case "arcane"->new Palette(Blocks.SPRUCE_PLANKS,Blocks.POLISHED_DIORITE,Blocks.PURPUR_PILLAR,Blocks.PURPUR_BLOCK,Blocks.SPRUCE_DOOR,Blocks.PURPLE_BED,Blocks.PURPLE_STAINED_GLASS);
            case "undead"->new Palette(Blocks.DARK_OAK_PLANKS,Blocks.DEEPSLATE_BRICKS,Blocks.POLISHED_BASALT,Blocks.BLACKSTONE,Blocks.DARK_OAK_DOOR,Blocks.BLACK_BED,Blocks.GRAY_STAINED_GLASS);
            case "illager"->new Palette(Blocks.DARK_OAK_PLANKS,Blocks.SPRUCE_PLANKS,Blocks.STRIPPED_DARK_OAK_LOG,Blocks.COBBLESTONE,Blocks.DARK_OAK_DOOR,Blocks.RED_BED,Blocks.ORANGE_STAINED_GLASS);
            case "angel"->new Palette(Blocks.SMOOTH_QUARTZ,Blocks.WHITE_TERRACOTTA,Blocks.QUARTZ_PILLAR,Blocks.SMOOTH_QUARTZ,Blocks.BIRCH_DOOR,Blocks.WHITE_BED,Blocks.LIGHT_BLUE_STAINED_GLASS);
            default->null;
        };
    }
    private static int height(ServerLevel l,int x,int z){
        return l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
    }
    private static boolean foundation(ServerLevel l,BlockPos p){
        var b=l.getBlockState(p);
        return b.getFluidState().isEmpty()&&b.isFaceSturdy(l,p,Direction.UP)&&!b.hasBlockEntity()
            &&!b.is(net.minecraft.tags.BlockTags.ICE)
            &&!b.is(Blocks.MAGMA_BLOCK)&&!b.is(Blocks.BEE_NEST)&&!b.is(Blocks.CACTUS)&&!b.is(Blocks.POWDER_SNOW);
    }
    private static House plan(ServerLevel l,ChunkPos c,int ox,int oz,Palette set){
        return plan(l,c,ox,oz,set,6,6);
    }
    private static House plan(ServerLevel l,ChunkPos c,int ox,int oz,Palette set,int width,int depth){
        if(ox+width>=16||oz+depth>=16)return null;
        int x=c.getMinBlockX()+ox,z=c.getMinBlockZ()+oz;
        int lo=Integer.MAX_VALUE,hi=Integer.MIN_VALUE;
        for(int i=0;i<width;i++)for(int j=0;j<depth;j++){int y=height(l,x+i,z+j);lo=Math.min(lo,y);hi=Math.max(hi,y);}
        if(hi-lo>1||l.isOutsideBuildHeight(new BlockPos(x,hi+4,z)))return null;
        var entry=new BlockPos(x+2,hi+1,z+depth);
        if(!l.getWorldBorder().isWithinBounds(entry)||!l.getBlockState(entry).isAir()
            ||!l.getBlockState(entry.above()).isAir()||Math.abs(height(l,entry.getX(),entry.getZ())-entry.getY())>1)return null;
        var bounds=new AABB(x,lo,z,x+width,hi+5,z+depth);
        if(!l.getEntitiesOfClass(LivingEntity.class,bounds,w->w.isAlive()&&!w.isSpectator()).isEmpty())return null;
        var result=new LinkedHashMap<BlockPos,BlockState>();
        for(int i=0;i<width;i++)for(int j=0;j<depth;j++){
            var cell=new BlockPos(x+i,hi,z+j);
            if(!l.getWorldBorder().isWithinBounds(cell))return null;
            if(GodoneOriginSpawn.underRoof(l,cell.above(4)))return null;
            for(int y=0;y<=4;y++)if(!l.getBlockState(cell.above(y)).isAir())return null;
            if(!foundation(l,cell.below())){
                if(!l.getBlockState(cell.below()).isAir()||!foundation(l,cell.below(2)))return null;
                result.put(cell.below(),set.floor.defaultBlockState());
            }
            result.put(cell,set.floor.defaultBlockState());
            result.put(cell.above(4),set.roof.defaultBlockState());
            boolean edge=i==0||i==width-1||j==0||j==depth-1;
            if(!edge)continue;
            boolean corner=(i==0||i==width-1)&&(j==0||j==depth-1);
            for(int y=1;y<=3;y++){
                var wall=corner?set.corner:set.wall;
                if(y==2&&(j==0&&(i==2||i==3)||i==0&&j==2||i==width-1&&j==3))wall=set.glass;
                result.put(cell.above(y),wall.defaultBlockState());
            }
        }
        var bottom=entry.north();
        var door=set.door.defaultBlockState().setValue(DoorBlock.FACING,Direction.SOUTH).setValue(DoorBlock.OPEN,false)
            .setValue(DoorBlock.POWERED,false).setValue(DoorBlock.HINGE,DoorHingeSide.LEFT);
        result.put(bottom,door.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        result.put(bottom.above(),door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        var bed=new BlockPos(x+2,hi+1,z+2);
        var state=set.bed.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH).setValue(BedBlock.OCCUPIED,false);
        result.put(bed.south(),state.setValue(BedBlock.PART,BedPart.FOOT));
        result.put(bed,state.setValue(BedBlock.PART,BedPart.HEAD));
        return new House(result,bed,entry,bounds);
    }
    private static boolean validateBuilt(ServerLevel l,House h){
        // The two house designs are single closed rooms. Check the actual written states and real stand beside the bed.
        if(h.blocks.entrySet().stream().anyMatch(e->!l.getBlockState(e.getKey()).equals(e.getValue())))return false;
        var bed=l.getBlockState(h.bed);
        if(!(bed.getBlock() instanceof BedBlock)||bed.getValue(BedBlock.PART)!=BedPart.HEAD||bed.getValue(BedBlock.OCCUPIED))return false;
        var stand=GodoneOriginSpawn.neighbors(h.bed,bed.getValue(BedBlock.FACING)).stream()
            .anyMatch(q->GodoneOriginSpawn.safe(l,q)&&GodoneOriginSpawn.underRoof(l,q));
        return stand&&h.blocks.values().stream().anyMatch(b->b.getBlock() instanceof DoorBlock&&!b.getValue(DoorBlock.OPEN));
    }
    private static boolean tryFound(ServerLevel l,ChunkPos chunk,String faction,Palette palette){
        if(l.getChunkSource().getChunkNow(chunk.x,chunk.z)==null||!l.getWorldBorder().isWithinBounds(chunk))return false;
        var map=SettlementMap.get(l);
        if(map.settlementAt(chunk).isPresent()||!GodoneOriginSpawn.candidateTowns(l,faction).isEmpty())return false;
        for(int z:new int[]{2,5,8}){
            var a=plan(l,chunk,1,z,palette);
            if(a==null){
                if(Boolean.getBoolean("godone.qa.birth")&&z==2){
                    int px=chunk.getMinBlockX()+1,pz=chunk.getMinBlockZ()+z;
                    int y=height(l,px,pz);var top=new BlockPos(px,y,pz);
                    LOG.info("GODONE_BIRTH_ROOM_PLAN_FAILED {} {} y={} block={} support={} sky={} floor={}",faction,chunk,y,l.getBlockState(top),foundation(l,top.below()),l.canSeeSky(top),l.getBlockState(top.below()));
                }
                continue;
            }
            
            var touched=new ArrayList<BlockPos>();
            boolean claim=false;
            try{
                for(var edit:a.blocks.entrySet()){
                    if(!l.getBlockState(edit.getKey()).isAir()||!l.setBlock(edit.getKey(),edit.getValue(),FLAGS))return false;
                    touched.add(edit.getKey());
                }
                if(!validateBuilt(l,a)||!map.addTownChunk(faction,chunk)){
                    if(Boolean.getBoolean("godone.qa.birth"))LOG.info("GODONE_BIRTH_ROOM_VERIFY_FAILED {} {} {}",faction,chunk,a.bed);
                    return false;
                }
                claim=true;
                var first=GodoneOriginSpawn.verifiedHome(l,a.bed,faction,Set.of());
                if(first==null)LOG.warn("GODONE_ORIGIN_FOUNDED faction={} chunk={} entrance not yet verified",faction,chunk);
                else LOG.info("GODONE_ORIGIN_FOUNDED dimension={} faction={} chunk={} verified_empty_homes=1",l.dimension().location(),faction,chunk);
                return true;
            }finally{
                if(!claim)for(var p:touched.reversed())l.setBlock(p,Blocks.AIR.defaultBlockState(),FLAGS);
            }
        }
        return false;
    }
    /** Existing reusable house geometry; place it only on a surveyed, claimed natural plot. */
    static BlockPos buildNaturalRoom(ServerLevel l,ChunkPos c,String town,String patron,int ordinal){
        var map=SettlementMap.get(l);
        if(!map.settlementAt(c).filter(town::equals).isPresent())return null;
        var set=palette(patron);if(set==null)set=palette("villager");
        int[][] offsets={{2,2},{9,2},{2,8},{9,8},{5,4}};
        for(int q=0;q<offsets.length;q++){
            long salt=l.getSeed()^c.toLong()^((long)ordinal*0x9E3779B97F4A7C15L);
            var rng=new SplittableRandom(salt+q*337L);
            var off=offsets[Math.floorMod(ordinal+q+Math.floorMod((int)salt,offsets.length),offsets.length)];
            int w=5+rng.nextInt(3),d=5+rng.nextInt(3);
            var house=plan(l,c,Math.min(off[0],15-w),Math.min(off[1],15-d),set,w,d);
            if(house==null)house=plan(l,c,off[0],off[1],set);
            if(house==null)continue;
            var changed=new ArrayList<BlockPos>();boolean accepted=false;
            try{
                for(var edit:house.blocks.entrySet()){
                    if(!l.getBlockState(edit.getKey()).isAir()||!l.setBlock(edit.getKey(),edit.getValue(),FLAGS))break;
                    changed.add(edit.getKey());
                }
                if(changed.size()!=house.blocks.size()||!validateBuilt(l,house))continue;
                var a=GodoneOriginSpawn.verifiedHome(l,house.bed,town,Set.of());
                if(a==null)continue;
                accepted=true;
                paveFrontage(l,house.entry,patron);
                return a.bed();
            }finally{
                if(!accepted)for(var pos:changed.reversed())l.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS);
            }
        }
        return null;
    }
    private static void paveFrontage(ServerLevel l,BlockPos door,String patron){
        var lane=switch(patron){
            case "mechanical"->Blocks.ANDESITE;
            case "arcane","angel"->Blocks.STONE_BRICKS;
            case "undead","illager"->Blocks.COBBLESTONE;
            default->Blocks.DIRT_PATH;
        };
        int prev=door.getY();
        for(int z=door.getZ();z<door.getZ()+12;z++){
            var middle=new BlockPos(door.getX(),0,z);
            if(!GodoneOriginSpawn.loaded(l,middle))break;
            int y=height(l,middle.getX(),middle.getZ());
            if(Math.abs(y-prev)>1)break;
            var row=new ArrayList<BlockPos>();
            for(int dx=-1;dx<=1;dx++){
                var at=middle.offset(dx,y,0);var b=l.getBlockState(at.below());
                if(!GodoneOriginSpawn.safe(l,at)||!b.is(net.minecraft.tags.BlockTags.DIRT))break;
                row.add(at.below());
            }
            if(row.size()!=3)break;
            for(var at:row)l.setBlock(at,lane.defaultBlockState(),FLAGS);
            prev=y;
        }
    }
    static ChunkPos neighborhood(ChunkPos base,int index,long seed){
        if(index==0)return base;
        var r=new Random(seed+0x9E3779B97F4A7C15L*index);
        int reach=Math.min(48,3+index/6);
        return new ChunkPos(base.x+r.nextInt(-reach,reach+1),base.z+r.nextInt(-reach,reach+1));
    }
    static ChunkPos realmBase(String faction){
        var list=GodoneOrigin.catalogue();
        for(int i=0;i<list.size();i++)if(list.get(i).id().equals(faction))
            return new ChunkPos(32+(i%3)*12,32+(i/3)*12);
        throw new IllegalArgumentException("Unknown divine quarter");
    }
    static ChunkPos divineSite(ChunkPos center,int rawIndex){
        int idx=Math.floorMod(rawIndex,81);if(idx==0)return center;
        // Co-prime stride covers each chunk exactly once and keeps quarters disjoint.
        int offset=Math.floorMod(40+idx*31,81);
        return new ChunkPos(center.x+offset%9-4,center.z+offset/9-4);
    }
    static void prepareInitial(ServerLevel level,String faction){
        if(!GodoneOriginSpawn.candidateTowns(level,faction).isEmpty())return;
        var origin=realmBase(faction);
        for(int i=0;i<3;i++){
            var c=divineSite(origin,i);
            if(!level.getWorldBorder().isWithinBounds(c))continue;
            level.getChunk(c.x,c.z);
            if(tryFound(level,c,faction,palette(faction)))return;
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()<30||s.getTickCount()%10!=0)return;
        var choice=GodoneOriginRuntime.choice(s).orElse(null);if(choice==null||s.getPlayerList().getPlayers().isEmpty())return;
        var l=s.getLevel(angelgate.Gate.HEAVEN);if(l==null)return;
        var done=DONE.computeIfAbsent(s,k->new HashSet<>());
        String faction=choice.kind()==GodoneOrigin.Kind.EXISTING&&!done.contains(choice.faction())?choice.faction()
            :GodoneOrigin.catalogue().stream().map(GodoneOrigin.Deity::id).filter(id->!done.contains(id)).findFirst().orElse(null);
        if(faction==null)return;
        var set=palette(faction);
        var existing=ACTIVE.get(s);
        if(!GodoneOriginSpawn.candidateTowns(l,faction).isEmpty()){
            if(existing!=null){existing.clear(l);ACTIVE.remove(s);}
            done.add(faction);return; // Never create another quarter for a registered faction.
        }
        var attempt=ACTIVE.computeIfAbsent(s,ignored->new Attempt());long now=l.getGameTime();if(now<attempt.retry)return;
        var spawn=realmBase(faction);
        if(attempt.hold!=null){
            if(l.getChunkSource().getChunkNow(attempt.hold.x,attempt.hold.z)==null&&now-attempt.added<75)return;
            try{if(tryFound(l,attempt.hold,faction,set)){ACTIVE.remove(s);done.add(faction);return;}}finally{attempt.clear(l);}
        }
        var map=SettlementMap.get(l);
        for(int i=0;i<5;i++){
            var part=divineSite(spawn,attempt.scan++);
            if(map.settlementAt(part).isPresent()||!l.getWorldBorder().isWithinBounds(part))continue;
            if(l.getChunkSource().getChunkNow(part.x,part.z)!=null){
                if(tryFound(l,part,faction,set)){ACTIVE.remove(s);done.add(faction);return;}
            }else{attempt.ticket(l,part,now);break;}
        }
        if(attempt.scan>=81){attempt.scan=0;attempt.retry=now+1200;}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        DONE.remove(e.getServer());var a=ACTIVE.remove(e.getServer());var heaven=e.getServer().getLevel(angelgate.Gate.HEAVEN);if(a!=null&&heaven!=null)a.clear(heaven);
    }
}
