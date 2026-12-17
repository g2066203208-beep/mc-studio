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
        boolean sewer=type.equals("SEWER");
        var diagnostics=new Rejections();
        var options=own.stream().filter(c->Math.max(Math.abs(c.x-center.x),Math.abs(c.z-center.z))<=5)
            .filter(c->level.getChunkSource().getChunkNow(c.x,c.z)!=null)
            .sorted(Comparator.<ChunkPos>comparingInt(c->Math.abs(c.x-center.x)+Math.abs(c.z-center.z)).thenComparingLong(ChunkPos::toLong))
            .limit(20).toList();
        for(var c:options)for(int[] shift:SAMPLES) {
            int x=c.getMiddleBlockX()+shift[0],z=c.getMiddleBlockZ()+shift[1];var p=new BlockPos(x,0,z);
            if(!level.getWorldBorder().isWithinBounds(p)){diagnostics.no("center_border",p,"");continue;}
            if(sewer){
                int surface=nativeTop(level,p,SURFACE);
                if(surface==Integer.MIN_VALUE){diagnostics.no("center_ground",p,"");continue;}
                if(surface<level.getMinBuildHeight()+12||surface>level.getMaxBuildHeight()-10)continue;
                // Vary both heading and outlet rise. Never change claim membership or tunnel into liquid.
                for(var rotation:Rotation.values())for(int depth:new int[]{7,8,6}){
                    var root=p.atY(surface+1-depth);
                    for(int rise:new int[]{7,6,8,5,9,10}){
                        var street=root.offset(new BlockPos(0,rise,6+rise).rotate(rotation));
                        if(!streetApproach(level,map,town,street,diagnostics))continue;
                        var plan=drain(root,palette,rotation,rise);
                        if(!check(level,map,town,plan,true,diagnostics))continue;
                        if(install(level,town,choice,type,plan,known,all,diagnostics))return Optional.of(plan.site);
                    }
                }
            }else{
                int y=platformY(level,map,town,p,type.equals("NOBLE"));
                if(y==Integer.MIN_VALUE||y<level.getMinBuildHeight()+12||y>level.getMaxBuildHeight()-10)continue;
                var plan=building(p.atY(y),palette,type.equals("NOBLE"),choice.god());
                if(!addFootings(level,plan,palette.base())||!check(level,map,town,plan,false,diagnostics))continue;
                if(install(level,town,choice,type,plan,known,all,diagnostics))return Optional.of(plan.site);
            }
        }
        diagnostics.log(town,type,center,options.size());
        return Optional.empty();
    }
    private static final class Rejections {
        final boolean enabled=Boolean.getBoolean("godone.qa.originBatch")||Boolean.getBoolean("godone.qa.originDistricts");
        final Map<String,Integer> counts=new LinkedHashMap<>();
        final Map<String,String> first=new LinkedHashMap<>();
        boolean no(String reason,BlockPos at,Object detail) {
            if(enabled){counts.merge(reason,1,Integer::sum);first.putIfAbsent(reason,at.toShortString()+"/"+detail);}
            return false;
        }
        void log(String town,String type,ChunkPos center,int count){
            if(enabled)LOG.info("GODONE_ORIGIN_DISTRICT_REJECT town={} type={} center={} warmedOptions={} reasons={} examples={}",
                town,type,center,count,counts,first);
        }
    }
    private static boolean install(ServerLevel l,String town,GodoneOrigin.Choice choice,String type,Plan p,List<Site> known,OriginDistricts owner,Rejections why){
        // All old states were checked to have no tile data. Roll back atomically if native bed/stand checks reject.
        var before=new LinkedHashMap<BlockPos,BlockState>();
        for(var row:p.blocks.entrySet()){
            var old=l.getBlockState(row.getKey());
            if(old==row.getValue())continue;
            before.put(row.getKey(),old);l.setBlock(row.getKey(),row.getValue(),FLAGS);
        }
        if(!valid(l,p.site)){
            var bed=l.getBlockState(p.site.bed());
            var detail="bed="+bed+",born="+GodoneOriginSpawn.safe(l,p.site.born())+",mentor="+GodoneOriginSpawn.safe(l,p.site.mentor())+
                ",destination="+GodoneOriginSpawn.safe(l,p.site.destination());
            before.forEach((at,state)->l.setBlock(at,state,FLAGS));
            return why.no("post_install_native",p.site.born(),detail);
        }
        if(p.water!=null)l.scheduleTick(p.water,net.minecraft.world.level.material.Fluids.WATER,1);
        known.add(p.site);owner.setDirty();
        LOG.info("GODONE_ORIGIN_DISTRICT_READY town={} faith={} type={} bed={}",town,choice.god(),type,p.site.bed());
        return true;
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
        final Rotation rotation;
        Site site;BlockPos water,street;
        Plan(BlockPos root){this(root,Rotation.NONE);}
        Plan(BlockPos root,Rotation rotation){this.root=root;this.rotation=rotation;}
        BlockPos at(int x,int y,int z){return root.offset(new BlockPos(x,y,z).rotate(rotation));}
        void block(int x,int y,int z,Block b){state(x,y,z,b.defaultBlockState());}
        void state(int x,int y,int z,BlockState b){blocks.put(at(x,y,z),rotation==Rotation.NONE?b:b.rotate(rotation));}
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
    private static Plan drain(BlockPos root,Palette m,Rotation rotation,int rise) {
        var plan=new Plan(root,rotation);
        for(int z=-5;z<=5;z++)for(int x=-4;x<=4;x++)for(int y=-1;y<=4;y++) {
            boolean wall=Math.abs(x)==4||Math.abs(z)==5;
            plan.block(x,y,z,y==-1||y>=4?m.base():wall?m.pillar():y==0?m.floor():Blocks.AIR);
        }
        // A real flowing, sealed two-block-deep channel; keep the aisle dry and connected on both ends.
        for(int z=-3;z<=3;z++){
            plan.block(2,0,z,z==3?Blocks.WATER:Blocks.AIR);
            plan.block(2,-1,z,m.base());
        }
        plan.water=plan.at(2,0,3);
        for(int z:new int[]{-3,0,3})plan.block(-3,1,z,Blocks.LANTERN);
        plan.bed(-2,1,-4,m.bed());
        plan.block(-2,1,1,Blocks.BARREL);
        for(int step=0;step<=rise;step++){
            int z=5+step,y=step;
            for(int x=-2;x<=2;x++)for(int h=0;h<=3;h++){
                if(Math.abs(x)==2){plan.block(x,y+h,z,m.pillar());continue;}
                if(h>0){plan.block(x,y+h,z,Blocks.AIR);continue;}
                if(step==0||step==rise)plan.block(x,y,z,m.base());
                else plan.state(x,y,z,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));
            }
            for(int x=-1;x<=1;x++)plan.block(x,y-1,z,m.base());
        }
        plan.street=plan.at(0,rise,6+rise);
        plan.site=new Site(plan.at(-2,1,-4),plan.at(-1,1,-4),plan.at(0,1,-4),plan.at(0,1,4));
        return plan;
    }
    private static boolean streetApproach(ServerLevel l,SettlementMap map,String town,BlockPos pos,Rejections why){
        if(!GodoneOriginSpawn.loaded(l,pos))return why.no("street_unloaded",pos,"");
        if(map.settlementAt(new ChunkPos(pos)).filter(town::equals).isEmpty())return why.no("street_other_claim",pos,"");
        int ground=nativeTop(l,pos,SURFACE);
        if(ground==Integer.MIN_VALUE)return why.no("street_no_native_ground",pos,"");
        if(Math.abs(ground-pos.getY())>1)return why.no("street_rise",pos,ground);
        for(int dy=1;dy<=2;dy++){
            var at=pos.atY(ground+dy);var state=l.getBlockState(at);
            if(!state.isAir()&&!soft(state)||!l.getFluidState(at).isEmpty())return why.no("street_clearance",at,state);
        }
        return true;
    }
    private static boolean check(ServerLevel l,SettlementMap map,String town,Plan p,boolean sewer,Rejections why) {
        var chunks=new HashSet<ChunkPos>();
        for(var at:p.blocks.keySet())chunks.add(new ChunkPos(at));
        for(var c:chunks){
            if(l.getChunkSource().getChunkNow(c.x,c.z)==null)return why.no("volume_unloaded",c.getMiddleBlockPosition(p.root.getY()),"");
            if(map.settlementAt(c).filter(town::equals).isEmpty())return why.no("volume_other_claim",c.getMiddleBlockPosition(p.root.getY()),"");
        }
        if(p.street!=null&&!streetApproach(l,map,town,p.street,why))return false;
        long cavity=0;
        int minX=Integer.MAX_VALUE,minY=minX,minZ=minX,maxX=Integer.MIN_VALUE,maxY=maxX,maxZ=maxX;
        for(var row:p.blocks.entrySet()){
            var at=row.getKey();
            minX=Math.min(at.getX(),minX);minY=Math.min(at.getY(),minY);minZ=Math.min(at.getZ(),minZ);
            maxX=Math.max(at.getX(),maxX);maxY=Math.max(at.getY(),maxY);maxZ=Math.max(at.getZ(),maxZ);
            if(l.isOutsideBuildHeight(at)||!l.getWorldBorder().isWithinBounds(at))return why.no("volume_border",at,"");
            if(!l.getFluidState(at).isEmpty())return why.no("volume_existing_fluid",at,l.getFluidState(at));
            if(l.getBlockEntity(at)!=null)return why.no("volume_block_entity",at,l.getBlockState(at));
            var old=l.getBlockState(at);
            if(old.isAir()){
                if(sewer&&at.getY()<=p.root.getY()+3)cavity++;
                continue;
            }
            if(soft(old))continue;
            if(!sewer||!UNDER.contains(old.getBlock()))return why.no("volume_non_native",at,old);
            // Never carve up into an obstruction above the proposed exterior landing plane.
            if(at.getY()>p.street.getY())return why.no("volume_above_landing",at,old);
        }
        if(sewer&&cavity>24)return why.no("volume_existing_cave",p.root,cavity);
        // Entity safety is based on voxels actually changed, not an unrelated aboveground radius.
        var box=new AABB(minX,minY,minZ,maxX+1,maxY+1,maxZ+1);
        for(var actor:l.getEntities((Entity)null,box,e->!e.isSpectator())){
            var body=actor.getBoundingBox();
            for(var row:p.blocks.entrySet()){
                var at=row.getKey();
                if(l.getBlockState(at)!=row.getValue()&&body.intersects(new AABB(at)))return why.no("volume_occupied",at,actor.getType());
            }
        }
        return true;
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
