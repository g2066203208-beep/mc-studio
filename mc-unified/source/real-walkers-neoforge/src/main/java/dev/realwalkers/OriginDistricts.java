package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/** Persistent, claim-scoped birthplaces. All writes are preflighted against loaded native terrain. */
final class OriginDistricts extends SavedData {
    record Site(BlockPos bed,BlockPos born,BlockPos mentor,BlockPos destination){}
    private record Palette(Block base,Block pillar,Block floor,Block glass,Block bed,Block roof){}
    private static final Factory<OriginDistricts> FACTORY=new Factory<>(OriginDistricts::new,OriginDistricts::load,null);
    private final Map<String,List<Site>> records=new LinkedHashMap<>();
    private static final int[][] SAMPLES={{0,0},{-3,0},{3,0},{0,-3},{0,3},{-3,-3},{3,3},{-3,3},{3,-3},{-5,0},{5,0},{0,-5},{0,5}};
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final Set<Block> SURFACE=Set.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.ROOTED_DIRT,
        Blocks.STONE,Blocks.ANDESITE,Blocks.GRANITE,Blocks.DIORITE,Blocks.CALCITE,Blocks.TUFF,Blocks.GRAVEL,
        Blocks.SAND,Blocks.RED_SAND,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.TERRACOTTA,Blocks.PODZOL);
    private static final Set<Block> UNDER=Set.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.ROOTED_DIRT,
        Blocks.STONE,Blocks.ANDESITE,Blocks.GRANITE,Blocks.DIORITE,Blocks.CALCITE,Blocks.TUFF,Blocks.DEEPSLATE,
        Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.TERRACOTTA,Blocks.PODZOL);

    static Optional<Site> prepare(ServerLevel level,GodoneOrigin.Choice choice,BlockPos near,String town) {
        if(!level.getServer().isSameThread()||!GodoneOrigin.supportsBackground(choice.kind(),choice.god())||town.isBlank())return Optional.empty();
        String type=choice.background().name();
        if(!Set.of("ORPHANAGE","SEWER","NOBLE").contains(type))return Optional.empty();
        var map=SettlementMap.get(level);var own=map.town(town);
        if(own.isEmpty())return Optional.empty();
        var all=level.getDataStorage().computeIfAbsent(FACTORY,"godone_origin_districts_v1");
        String key=town+"/"+choice.god()+"/"+type;
        var reserved=new HashSet<BlockPos>();
        for(var a:GodoneOriginSpawn.data(level.getServer().overworld()).arrivals.values())if(a.house())reserved.add(a.bed());
        var known=all.records.computeIfAbsent(key,k->new ArrayList<>());
        for(var site:known)if(!reserved.contains(site.bed())&&valid(level,site))return Optional.of(site);
        if(known.size()>=24)return Optional.empty();
        var palette=palette(choice.god());
        var center=new ChunkPos(near);
        var options=own.stream().filter(c->Math.max(Math.abs(c.x-center.x),Math.abs(c.z-center.z))<=5)
            .filter(c->level.getChunkSource().getChunkNow(c.x,c.z)!=null)
            .sorted(Comparator.<ChunkPos>comparingInt(c->Math.abs(c.x-center.x)+Math.abs(c.z-center.z)).thenComparingLong(ChunkPos::toLong))
            .limit(20).toList();
        for(var c:options)for(int[] shift:SAMPLES) {
            int x=c.getMiddleBlockX()+shift[0],z=c.getMiddleBlockZ()+shift[1];var p=new BlockPos(x,0,z);
            if(!level.getWorldBorder().isWithinBounds(p))continue;
            int y;
            if(type.equals("SEWER")) {
                int surface=nativeTop(level,p,SURFACE);
                if(surface==Integer.MIN_VALUE)continue;
                y=surface+1;
            } else {
                y=platformY(level,map,town,p,type.equals("NOBLE"));
                if(y==Integer.MIN_VALUE)continue;
            }
            if(y<level.getMinBuildHeight()+12||y>level.getMaxBuildHeight()-10)continue;
            var b=new BlockPos(x,y,z);
            var plan=type.equals("SEWER")?drain(b,palette):building(b,palette,type.equals("NOBLE"),choice.god());
            if(!type.equals("SEWER")&&!addFootings(level,plan,palette.base()))continue;
            if(!check(level,map,town,plan,type.equals("SEWER")))continue;
            for(var row:plan.blocks.entrySet())level.setBlock(row.getKey(),row.getValue(),FLAGS);
            if(plan.water!=null)level.scheduleTick(plan.water,net.minecraft.world.level.material.Fluids.WATER,1);
            known.add(plan.site);all.setDirty();
            if(!valid(level,plan.site)) {
                LOG.warn("GODONE_ORIGIN_DISTRICT_INVALID town={} type={} birth={}",town,type,plan.site.born());
                return Optional.empty();
            }
            LOG.info("GODONE_ORIGIN_DISTRICT_READY town={} faith={} type={} bed={}",town,choice.god(),type,plan.site.bed());
            return Optional.of(plan.site);
        }
        return Optional.empty();
    }
    private static boolean valid(ServerLevel l,Site s) {
        if(!GodoneOriginSpawn.loaded(l,s.bed())||!GodoneOriginSpawn.safe(l,s.born())||
            !GodoneOriginSpawn.safe(l,s.mentor())||!GodoneOriginSpawn.safe(l,s.destination()))return false;
        var bed=l.getBlockState(s.bed());
        return bed.getBlock() instanceof BedBlock&&bed.getValue(BedBlock.PART)==BedPart.HEAD&&!bed.getValue(BedBlock.OCCUPIED);
    }
    private static boolean soft(BlockState state) {
        return state.is(Blocks.SHORT_GRASS)||state.is(Blocks.FERN)||state.is(Blocks.DEAD_BUSH)||
            state.is(Blocks.SNOW)&&state.getValue(SnowLayerBlock.LAYERS)<=2;
    }
    /** First opaque/existing surface, skipping only thin native cover, never logs, roofs or powder snow. */
    private static int nativeTop(ServerLevel l,BlockPos column,Set<Block> soils){
        if(!GodoneOriginSpawn.loaded(l,column))return Integer.MIN_VALUE;
        int surface=l.getHeight(Heightmap.Types.WORLD_SURFACE,column.getX(),column.getZ())-1;
        for(int y=surface;y>=surface-3;y--){
            var q=column.atY(y);var b=l.getBlockState(q);
            if(b.isAir()||soft(b))continue;
            return soils.contains(b.getBlock())&&l.getFluidState(q).isEmpty()&&b.isFaceSturdy(l,q,Direction.UP)&&l.getBlockEntity(q)==null?y:Integer.MIN_VALUE;
        }
        return Integer.MIN_VALUE;
    }
    private static List<BlockPos> footprint(BlockPos p,boolean noble) {
        int w=noble?5:4,front=noble?6:5,back=-front;
        var out=new ArrayList<BlockPos>();
        for(int z=back;z<=front;z++)for(int x=-w;x<=w;x++)
            if(noble||z!=back||Math.abs(x)!=w)out.add(p.offset(x,0,z));
        out.add(p.offset(0,0,front+1));return out;
    }
    private static int platformY(ServerLevel l,SettlementMap map,String town,BlockPos p,boolean noble) {
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        var footprint=footprint(p,noble);var chunks=new HashSet<ChunkPos>();
        for(var site:footprint)chunks.add(new ChunkPos(site));
        for(var c:chunks)if(l.getChunkSource().getChunkNow(c.x,c.z)==null||map.settlementAt(c).filter(town::equals).isEmpty())return Integer.MIN_VALUE;
        for(var q:footprint){
            int ground=nativeTop(l,q,SURFACE);
            if(ground==Integer.MIN_VALUE)return Integer.MIN_VALUE;
            min=Math.min(ground,min);max=Math.max(ground,max);
            if(max-min>3)return Integer.MIN_VALUE;
        }
        return max+1;
    }
    private static boolean addFootings(ServerLevel l,Plan p,Block masonry) {
        var footings=new LinkedHashMap<BlockPos,BlockState>();
        for(var q:p.surfaceFootprint){
            int top=nativeTop(l,q,SURFACE);
            if(top==Integer.MIN_VALUE||top>=q.getY()||q.getY()-top>4)return false;
            for(int y=top+1;y<q.getY();y++)footings.put(q.atY(y),masonry.defaultBlockState());
        }
        footings.putAll(p.blocks);p.blocks.clear();p.blocks.putAll(footings);return true;
    }
    private static Palette palette(String faith) {
        return switch(faith){
            case "mechanical"->new Palette(Blocks.TUFF_BRICKS,Blocks.POLISHED_ANDESITE,Blocks.DARK_OAK_PLANKS,Blocks.GRAY_STAINED_GLASS,Blocks.BROWN_BED,Blocks.CUT_COPPER);
            case "arcane"->new Palette(Blocks.CALCITE,Blocks.POLISHED_BLACKSTONE_BRICKS,Blocks.CHERRY_PLANKS,Blocks.PURPLE_STAINED_GLASS,Blocks.PURPLE_BED,Blocks.DEEPSLATE_TILES);
            case "undead"->new Palette(Blocks.DEEPSLATE_BRICKS,Blocks.POLISHED_BASALT,Blocks.DARK_OAK_PLANKS,Blocks.GREEN_STAINED_GLASS,Blocks.GREEN_BED,Blocks.POLISHED_BLACKSTONE_BRICKS);
            case "illager"->new Palette(Blocks.STONE_BRICKS,Blocks.DARK_OAK_LOG,Blocks.SPRUCE_PLANKS,Blocks.RED_STAINED_GLASS,Blocks.RED_BED,Blocks.MUD_BRICKS);
            default->new Palette(Blocks.MUD_BRICKS,Blocks.STRIPPED_OAK_LOG,Blocks.OAK_PLANKS,Blocks.LIGHT_BLUE_STAINED_GLASS,Blocks.BLUE_BED,Blocks.BRICKS);
        };
    }
    private static final class Plan {
        final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();
        final Set<BlockPos> surfaceFootprint=new HashSet<>();
        final BlockPos root;
        Site site;BlockPos water,street;
        Plan(BlockPos root){this.root=root;}
        void block(int x,int y,int z,Block b){state(x,y,z,b.defaultBlockState());}
        void state(int x,int y,int z,BlockState b){blocks.put(root.offset(x,y,z),b);}
        void bed(int x,int y,int z,Block b){
            state(x,y,z,b.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH).setValue(BedBlock.PART,BedPart.HEAD));
            state(x,y,z+1,b.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH).setValue(BedBlock.PART,BedPart.FOOT));
        }
    }
    private static Plan building(BlockPos b,Palette m,boolean noble,String faith){
        int w=noble?5:4,front=noble?6:5,back=noble?-6:-5;
        var plan=new Plan(b);
        for(int z=back;z<=front;z++)for(int x=-w;x<=w;x++){
            // Cut the rear corners into the church apse; manors use a rectilinear facade.
            if(!noble&&z==back&&Math.abs(x)==w)continue;
            var foot=b.offset(x,0,z);
            plan.surfaceFootprint.add(foot);
            plan.block(x,0,z,Math.abs(x)==w||z==back||z==front?m.base():m.floor());
            boolean edge=Math.abs(x)==w||z==front||z==back||!noble&&z==back+1&&Math.abs(x)==w-1;
            boolean column=Math.abs(x)==w&&(z==back||z==front||z==0)
                ||z==front&&Math.abs(x)==2||noble&&z==back&&Math.abs(x)==2;
            for(int y=1;y<=4;y++){
                Block block=Blocks.AIR;
                if(edge)block=column?m.pillar():y==2&&z%2==0?m.glass():m.base();
                if(z==front&&Math.abs(x)<=1&&y<=2)block=Blocks.AIR;
                // Real dorm aperture and manor anteroom: open in the middle for path finding.
                if(z==-1&&Math.abs(x)>=2&&Math.abs(x)<w&&y<=3)block=y==2?m.glass():m.pillar();
                plan.block(x,y,z,block);
            }
            int roof=5+(w-Math.abs(x))/((faith.equals("mechanical")||faith.equals("illager"))?3:2);
            plan.block(x,roof,z,m.roof());
            for(int y=5;y<roof;y++)if(z==back||z==front)plan.block(x,y,z,m.base());
        }
        plan.surfaceFootprint.add(b.offset(0,0,front+1));
        plan.state(0,0,front+1,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
        plan.bed(-w+1,1,back+1,m.bed());
        if(!noble)plan.bed(w-1,1,back+1,m.bed());
        else {plan.block(-3,1,3,Blocks.BOOKSHELF);plan.block(3,1,3,Blocks.BOOKSHELF);}
        for(int z:new int[]{back+1,1,front-1}) {
            plan.state(0,4,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            plan.block(0,5,z,m.roof());
        }
        if(!noble){
            plan.block(2,1,front-1,m.base());plan.block(2,2,front-1,Blocks.AMETHYST_BLOCK);
            plan.block(3,1,front-2,m.floor());
        }else{
            plan.block(0,1,front-1,m.pillar());plan.block(0,2,front-1,Blocks.FLOWER_POT);
        }
        plan.street=b.offset(0,0,front+2);
        plan.site=new Site(b.offset(-w+1,1,back+1),b.offset(-w+2,1,back+1),b.offset(0,1,back+1),b.offset(0,1,2));
        return plan;
    }
    private static Plan drain(BlockPos surface,Palette m) {
        var b=surface.below(7);
        var plan=new Plan(b);
        for(int z=-5;z<=5;z++)for(int x=-4;x<=4;x++)for(int y=-1;y<=4;y++) {
            boolean wall=Math.abs(x)==4||Math.abs(z)==5;
            plan.block(x,y,z,y==-1||y>=4?m.base():wall?m.pillar():y==0?m.floor():Blocks.AIR);
        }
        // A real flowing, sealed two-block-deep channel; keep the aisle dry and connected on both ends.
        for(int z=-3;z<=3;z++){
            plan.block(2,0,z,z==3?Blocks.WATER:Blocks.AIR);
            plan.block(2,-1,z,m.base());
        }
        plan.water=b.offset(2,0,3);
        for(int z:new int[]{-3,0,3})plan.block(-3,1,z,Blocks.LANTERN);
        plan.bed(-2,1,-4,m.bed());
        plan.block(-2,1,1,Blocks.BARREL);
        for(int step=0;step<=7;step++){
            int z=5+step,y=step;
            for(int x=-2;x<=2;x++)for(int h=0;h<=3;h++){
                if(Math.abs(x)==2){plan.block(x,y+h,z,m.pillar());continue;}
                if(h>0){plan.block(x,y+h,z,Blocks.AIR);continue;}
                if(step==0||step==7)plan.block(x,y,z,m.base());
                else plan.state(x,y,z,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));
            }
            for(int x=-1;x<=1;x++)plan.block(x,y-1,z,m.base());
        }
        plan.street=b.offset(0,7,13);
        plan.site=new Site(b.offset(-2,1,-4),b.offset(-1,1,-4),b.offset(0,1,-4),b.offset(0,1,4));
        return plan;
    }
    private static boolean check(ServerLevel l,SettlementMap map,String town,Plan p,boolean sewer) {
        var chunks=new HashSet<ChunkPos>();
        for(var at:p.blocks.keySet())chunks.add(new ChunkPos(at));
        if(p.street!=null)chunks.add(new ChunkPos(p.street));
        for(var c:chunks)if(l.getChunkSource().getChunkNow(c.x,c.z)==null||map.settlementAt(c).filter(town::equals).isEmpty())return false;
        if(p.street!=null){
            int ground=nativeTop(l,p.street,SURFACE);
            if(ground==Integer.MIN_VALUE||Math.abs(ground-p.street.getY())>1)return false;
            for(int dy=1;dy<=2;dy++){
                var pos=p.street.atY(ground+dy);var state=l.getBlockState(pos);
                if(!state.isAir()&&!soft(state)||!l.getFluidState(pos).isEmpty())return false;
            }
        }
        long ratio=0;
        for(var row:p.blocks.entrySet()){
            var at=row.getKey();if(l.isOutsideBuildHeight(at)||!l.getWorldBorder().isWithinBounds(at)||
                !l.getFluidState(at).isEmpty()||l.getBlockEntity(at)!=null)return false;
            var old=l.getBlockState(at);
            if(old.isAir()){
                if(sewer&&at.getY()<=p.root.getY()+3)ratio++;
                continue;
            }
            if(soft(old))continue;
            if(!sewer||!UNDER.contains(old.getBlock()))return false;
            // Only construction slices beneath native surface may be carved, not exposed roads or terrain works.
            if(at.getY()>p.root.getY()+7)return false;
        }
        if(sewer&&ratio>24)return false; // avoid carving a dry-looking section into an open cave.
        int r=sewer?14:8;
        var q=p.root;
        var bounds=new AABB(q.getX()-r,q.getY()-1,q.getZ()-r,q.getX()+r+1,q.getY()+11,q.getZ()+r+1);
        return l.getEntities((Entity)null,bounds,e->!e.isSpectator()).isEmpty();
    }
    private static OriginDistricts load(CompoundTag root,HolderLookup.Provider registries){
        var d=new OriginDistricts();
        for(String k:root.getAllKeys()){
            var out=new ArrayList<Site>();
            for(var tag:root.getList(k,Tag.TAG_COMPOUND)){
                var r=(CompoundTag)tag;
                if(r.contains("Bed",Tag.TAG_LONG)&&r.contains("Born",Tag.TAG_LONG)&&r.contains("Mentor",Tag.TAG_LONG)&&r.contains("Destination",Tag.TAG_LONG))
                    out.add(new Site(BlockPos.of(r.getLong("Bed")),BlockPos.of(r.getLong("Born")),BlockPos.of(r.getLong("Mentor")),BlockPos.of(r.getLong("Destination"))));
            }
            d.records.put(k,out);
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider registries){
        records.forEach((key,sites)->{var list=new ListTag();
            for(var s:sites){var n=new CompoundTag();n.putLong("Bed",s.bed().asLong());n.putLong("Born",s.born().asLong());
                n.putLong("Mentor",s.mentor().asLong());n.putLong("Destination",s.destination().asLong());list.add(n);}
            if(!list.isEmpty())root.put(key,list);
        });
        return root;
    }
}
