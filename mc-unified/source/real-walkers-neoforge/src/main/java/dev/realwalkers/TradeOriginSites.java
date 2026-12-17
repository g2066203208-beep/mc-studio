package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/** Small, permanent starter venues, built only in already-loaded, vacant claim lots. */
final class TradeOriginSites extends SavedData {
    private static final Factory<TradeOriginSites> FACTORY=new Factory<>(TradeOriginSites::new,TradeOriginSites::load,null);
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private final Map<String,List<OriginDistricts.Site>> entries=new LinkedHashMap<>();
    private static final Set<Block> NATURAL_GRADE=Set.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.ROOTED_DIRT,
        Blocks.STONE,Blocks.ANDESITE,Blocks.GRANITE,Blocks.DIORITE,Blocks.CALCITE,Blocks.TUFF,Blocks.GRAVEL,
        Blocks.SAND,Blocks.RED_SAND,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.TERRACOTTA,Blocks.PODZOL,Blocks.SNOW_BLOCK);
    private static final Set<Block> NATURAL_GROWTH=Set.of(Blocks.SHORT_GRASS,Blocks.FERN,Blocks.SNOW);
    private record Palette(Block masonry,Block trim,Block floor,Block roof,Block window,Block bed,Block flag){}
    private record Venue(int radius,int depth,int stories,int roof){}
    private static Venue venue(GodoneOrigin.Background b){
        return switch(b){
            case FARM->new Venue(4,4,3,3);
            case APPRENTICE->new Venue(4,5,4,0);
            case MERCHANT->new Venue(5,4,3,1);
            case GUARD->new Venue(4,6,4,2);
            case COURIER->new Venue(4,5,4,3);
            case HEALER->new Venue(4,4,4,0);
            case TRAVELER->new Venue(5,6,4,3);
            default->null;
        };
    }
    static Optional<OriginDistricts.Site> prepare(ServerLevel level,GodoneOrigin.Choice choice,BlockPos near,String town){
        var type=choice.background();
        var form=venue(type);
        if(form==null||!level.getServer().isSameThread()||!GodoneOrigin.supportsBackground(choice.kind(),choice.god())||town.isBlank())return Optional.empty();
        var map=SettlementMap.get(level);
        var owned=map.town(town);if(owned.isEmpty())return Optional.empty();
        var key=town+"/"+choice.god()+"/"+type.name();
        var data=level.getDataStorage().computeIfAbsent(FACTORY,"godone_trade_origin_sites_v1");
        var known=data.entries.computeIfAbsent(key,k->new ArrayList<>());
        var reserved=new HashSet<BlockPos>();
        for(var arrival:GodoneOriginSpawn.data(level.getServer().overworld()).arrivals.values())if(arrival.house())reserved.add(arrival.bed());
        for(var site:known)if(!reserved.contains(site.bed())&&valid(level,site))return Optional.of(site);
        if(known.size()>=24)return Optional.empty();
        var center=new ChunkPos(near);
        var options=owned.stream().filter(c->Math.max(Math.abs(c.x-center.x),Math.abs(c.z-center.z))<=5)
            .filter(c->level.getChunkSource().getChunkNow(c.x,c.z)!=null)
            .sorted(Comparator.<ChunkPos>comparingInt(c->Math.abs(c.x-center.x)+Math.abs(c.z-center.z)).thenComparingLong(ChunkPos::toLong))
            .limit(22).toList();
        var materials=palette(choice.god());
        for(var c:options)for(var shift:LOT_OFFSETS){
            int x=c.getMiddleBlockX()+shift[0],z=c.getMiddleBlockZ()+shift[1];
            var p=new BlockPos(x,0,z);if(!level.getWorldBorder().isWithinBounds(p))continue;
            var seed=layout(p,form,materials,type);
            var ground=grade(level,map,town,seed);
            if(ground.isEmpty())continue;
            int y=ground.values().stream().mapToInt(Integer::intValue).max().orElseThrow()+1;
            if(y>level.getMaxBuildHeight()-form.stories()-6||y<=level.getMinBuildHeight()+2)continue;
            var plan=layout(p.atY(y),form,materials,type);
            // Bound foundations to three air blocks per low column; high native terrain is never cut.
            support(plan,ground,materials.masonry);
            if(!entrance(level,map,town,plan,form,materials,type)||!fits(level,map,town,plan))continue;
            var prior=new LinkedHashMap<BlockPos,BlockState>();
            for(var row:plan.blocks.entrySet()){
                var old=level.getBlockState(row.getKey());
                if(!old.equals(row.getValue())){prior.put(row.getKey(),old);level.setBlock(row.getKey(),row.getValue(),FLAGS);}
            }
            if(!valid(level,plan.site)){
                var written=new ArrayList<>(prior.entrySet());Collections.reverse(written);
                for(var row:written)level.setBlock(row.getKey(),row.getValue(),FLAGS);
                continue;
            }
            known.add(plan.site);data.setDirty();
            LOG.info("GODONE_TRADE_ORIGIN_SITE_READY town={} faith={} background={} bed={}",town,choice.god(),type,plan.site.bed());
            return Optional.of(plan.site);
        }
        return Optional.empty();
    }

    private static final List<int[]> LOT_OFFSETS=lotOffsets();
    private static List<int[]> lotOffsets(){
        var out=new ArrayList<int[]>();
        for(int x=-9;x<=9;x+=3)for(int z=-9;z<=9;z+=3)out.add(new int[]{x,z});
        out.sort(Comparator.comparingInt(a->a[0]*a[0]+a[1]*a[1]));
        return List.copyOf(out);
    }
    private static Integer naturalSurface(ServerLevel l,int x,int z){
        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        var g=new BlockPos(x,y,z);
        for(int n=0;n<2&&NATURAL_GROWTH.contains(l.getBlockState(g).getBlock());n++)g=g.below();
        var nativeState=l.getBlockState(g);
        if(!NATURAL_GRADE.contains(nativeState.getBlock())||!l.getFluidState(g).isEmpty()||!nativeState.isFaceSturdy(l,g,Direction.UP))return null;
        if(!l.canSeeSky(g.above())&&!l.canSeeSky(g.above(2)))return null;
        return g.getY();
    }
    private static long column(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
    private static Map<Long,Integer> grade(ServerLevel l,SettlementMap map,String town,Plan seed){
        var pitch=new HashMap<Long,Integer>();int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(var p:seed.footprint){
            if(!GodoneOriginSpawn.loaded(l,p)||!l.getWorldBorder().isWithinBounds(p)||map.settlementAt(new ChunkPos(p)).filter(town::equals).isEmpty())return Map.of();
            Integer y=naturalSurface(l,p.getX(),p.getZ());if(y==null)return Map.of();
            pitch.put(column(p.getX(),p.getZ()),y);min=Math.min(min,y);max=Math.max(max,y);
            if(max-min>3)return Map.of();
        }
        return pitch;
    }
    private static void support(Plan p,Map<Long,Integer> grade,Block material){
        for(var top:p.footprint){
            int bottom=grade.get(column(top.getX(),top.getZ()));
            for(int y=bottom+1;y<top.getY();y++)p.blocks.put(top.atY(y),material.defaultBlockState());
            p.nativeGrade.put(column(top.getX(),top.getZ()),bottom);
        }
    }
    private static boolean entrance(ServerLevel l,SettlementMap map,String town,Plan p,Venue form,Palette material,GodoneOrigin.Background type){
        // Ramp to existing grade beside the farm garden (other roles may use any front lane).
        for(int lane:type==GodoneOrigin.Background.FARM?new int[]{-1}:new int[]{0,-1,1}){
            var ramp=new LinkedHashMap<BlockPos,BlockState>();var grades=new HashMap<Long,Integer>();
            int deck=p.b.getY(),run=form.depth()+2;
            for(int step=0;step<5;step++){
                var at=p.b.offset(lane,0,run+step);
                if(!GodoneOriginSpawn.loaded(l,at)||!l.getWorldBorder().isWithinBounds(at)||
                   map.settlementAt(new ChunkPos(at)).filter(town::equals).isEmpty())break;
                var ground=naturalSurface(l,at.getX(),at.getZ());if(ground==null||ground>deck)break;
                var landing=at.atY(ground+1);
                if(ground>=deck-1){
                    if(!GodoneOriginSpawn.safe(l,landing)&&!naturalCover(l,landing,ground))break;
                    if(l.getBlockState(landing).is(Blocks.SNOW)||NATURAL_GROWTH.contains(l.getBlockState(landing).getBlock()))
                        ramp.put(landing,Blocks.AIR.defaultBlockState());
                    grades.put(column(at.getX(),at.getZ()),ground);
                    p.blocks.putAll(ramp);p.nativeGrade.putAll(grades);return true;
                }
                // One block of rise per horizontal stair. Fill only air or natural cover.
                if(deck-ground>4)break;
                int stair=deck-1;grades.put(column(at.getX(),at.getZ()),ground);
                for(int yy=ground+1;yy<stair;yy++)ramp.put(at.atY(yy),material.masonry.defaultBlockState());
                ramp.put(at.atY(stair),Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
                ramp.put(at.atY(stair+1),Blocks.AIR.defaultBlockState());
                ramp.put(at.atY(stair+2),Blocks.AIR.defaultBlockState());
                deck--;
            }
        }
        return false;
    }
    private static boolean naturalCover(ServerLevel l,BlockPos p,int ground){
        return p.getY()==ground+1&&NATURAL_GROWTH.contains(l.getBlockState(p).getBlock())&&l.isEmptyBlock(p.above());
    }

    private static boolean valid(ServerLevel level,OriginDistricts.Site site){
        if(!GodoneOriginSpawn.loaded(level,site.bed())||!GodoneOriginSpawn.safe(level,site.born())||
           !GodoneOriginSpawn.safe(level,site.mentor())||!GodoneOriginSpawn.safe(level,site.destination()))return false;
        var state=level.getBlockState(site.bed());
        return state.getBlock() instanceof BedBlock&&state.getValue(BedBlock.PART)==BedPart.HEAD&&!state.getValue(BedBlock.OCCUPIED);
    }
    private static Palette palette(String faith){
        return switch(faith){
            case "mechanical"->new Palette(Blocks.TUFF_BRICKS,Blocks.POLISHED_ANDESITE,Blocks.SPRUCE_PLANKS,Blocks.CUT_COPPER,Blocks.ORANGE_STAINED_GLASS,Blocks.ORANGE_BED,Blocks.ORANGE_WOOL);
            case "arcane"->new Palette(Blocks.CALCITE,Blocks.POLISHED_BLACKSTONE_BRICKS,Blocks.CHERRY_PLANKS,Blocks.DEEPSLATE_TILES,Blocks.PURPLE_STAINED_GLASS,Blocks.PURPLE_BED,Blocks.PURPLE_WOOL);
            case "undead"->new Palette(Blocks.DEEPSLATE_BRICKS,Blocks.POLISHED_BASALT,Blocks.DARK_OAK_PLANKS,Blocks.POLISHED_BLACKSTONE_BRICKS,Blocks.GREEN_STAINED_GLASS,Blocks.GREEN_BED,Blocks.GREEN_WOOL);
            case "illager"->new Palette(Blocks.STONE_BRICKS,Blocks.DARK_OAK_LOG,Blocks.SPRUCE_PLANKS,Blocks.MUD_BRICKS,Blocks.RED_STAINED_GLASS,Blocks.RED_BED,Blocks.RED_WOOL);
            default->new Palette(Blocks.MUD_BRICKS,Blocks.STRIPPED_OAK_LOG,Blocks.OAK_PLANKS,Blocks.BRICKS,Blocks.LIGHT_BLUE_STAINED_GLASS,Blocks.BLUE_BED,Blocks.LIGHT_BLUE_WOOL);
        };
    }
    private static final class Plan {
        final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();
        final Set<BlockPos> footprint=new LinkedHashSet<>();
        final Map<Long,Integer> nativeGrade=new HashMap<>();
        final BlockPos b;
        OriginDistricts.Site site;
        Plan(BlockPos p){b=p;}
        void block(int x,int y,int z,Block block){place(x,y,z,block.defaultBlockState());}
        void place(int x,int y,int z,BlockState state){blocks.put(b.offset(x,y,z),state);}
        void bed(int x,int z,Block bed){
            place(x,1,z,bed.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH).setValue(BedBlock.PART,BedPart.HEAD));
            place(x,1,z+1,bed.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH).setValue(BedBlock.PART,BedPart.FOOT));
        }
    }
    private static Plan layout(BlockPos b,Venue form,Palette m,GodoneOrigin.Background type){
        var p=new Plan(b);int w=form.radius(),d=form.depth(),h=form.stories();
        for(int z=-d;z<=d;z++)for(int x=-w;x<=w;x++){
            if(type==GodoneOrigin.Background.HEALER&&z==-d&&Math.abs(x)==w)continue;
            p.footprint.add(b.offset(x,0,z));
            boolean edge=Math.abs(x)==w||Math.abs(z)==d;
            boolean column=(Math.abs(x)==w&&(Math.abs(z)==d||z==0))||(Math.abs(z)==d&&Math.abs(x)==2);
            p.block(x,0,z,edge?m.masonry:Math.abs(x)<=1&&type==GodoneOrigin.Background.GUARD?Blocks.SMOOTH_STONE:m.floor);
            for(int y=1;y<=h;y++){
                Block block=Blocks.AIR;
                if(edge)block=column?m.trim:y==2&&(x+z)%2==0?m.window:m.masonry;
                if(z==d&&Math.abs(x)<=1&&y<=2)block=Blocks.AIR;
                if(type==GodoneOrigin.Background.MERCHANT&&z==d&&Math.abs(x)>=3&&y<=2&&!column)block=Blocks.AIR;
                if(z==-2&&Math.abs(x)>=2&&Math.abs(x)<w&&y<=2)block=y==2?m.window:m.trim;
                p.block(x,y,z,block);
            }
            int r=h+1+switch(form.roof){
                case 1->Math.min(1,(w-Math.abs(x))/3);
                case 2->0;
                case 3->Math.min(2,(w-Math.abs(x))/2);
                default->Math.min(1,(d-Math.abs(z))/3);
            };
            for(int y=h+1;y<r;y++)if(edge)p.block(x,y,z,m.masonry);
            p.block(x,r,z,m.roof);
            if(form.roof==2&&edge&&(x+z)%2==0)p.block(x,r+1,z,m.trim);
        }
        for(int x=-1;x<=1;x++){
            p.footprint.add(b.offset(x,0,d+1));
            p.place(x,0,d+1,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
            p.block(x,1,d+1,Blocks.AIR);p.block(x,2,d+1,Blocks.AIR);
        }
        int bx=-w+1,bz=-d+1;
        p.bed(bx,bz,m.bed);
        p.block(w-1,1,bz,Blocks.BARREL);
        p.block(0,h,1,m.floor);
        p.place(0,h-1,1,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        p.block(0,3,d,m.flag);
        for(int x:new int[]{-w,w})p.block(x,h+1,d,m.flag);
        switch(type){
            case FARM->{
                p.block(-3,1,1,Blocks.BARREL);p.block(3,1,1,Blocks.CRAFTING_TABLE);
                p.block(3,1,2,Blocks.COMPOSTER);
                // Keep the family plot reachable through the actual front door and porch.
                for(int x=0;x<=2;x++)for(int z=d+2;z<=d+3;z++){
                    p.footprint.add(b.offset(x,0,z));
                    p.block(x,0,z,Blocks.COARSE_DIRT);p.block(x,1,z,Blocks.AIR);p.block(x,2,z,Blocks.AIR);
                }
                // Preserve a solid boundary so the real water source can't spill onto the path.
                for(int x=3;x<=5;x++)for(int z=d+2;z<=d+4;z++){
                    p.footprint.add(b.offset(x,0,z));
                    if(x==4&&z==d+3){
                        p.block(x,0,z,Blocks.WATER);p.block(x,1,z,Blocks.AIR);
                    }else{
                        p.place(x,0,z,Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
                        p.place(x,1,z,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
                    }
                    p.block(x,2,z,Blocks.AIR);
                }
            }
            case APPRENTICE->{p.block(-3,1,1,Blocks.CRAFTING_TABLE);p.block(-3,1,2,Blocks.SMITHING_TABLE);p.block(3,1,2,Blocks.GRINDSTONE);p.block(3,1,3,Blocks.FURNACE);}
            case MERCHANT->{for(int x:new int[]{-4,-3,3,4})p.block(x,1,1,Blocks.BARREL);
                for(int x:new int[]{-4,-3,3,4})p.block(x,3,d,m.flag);p.block(3,1,2,Blocks.CHEST);}
            case GUARD->{p.bed(3,bz,m.bed);p.block(-3,1,1,Blocks.BARREL);p.block(3,1,2,Blocks.SMITHING_TABLE);p.block(-3,1,3,Blocks.CHAIN);}
            case COURIER->{p.block(-3,1,1,Blocks.LECTERN);p.block(3,1,1,Blocks.BARREL);p.block(3,1,2,Blocks.CHEST);p.block(-3,1,3,Blocks.BOOKSHELF);}
            case HEALER->{p.block(-3,1,1,Blocks.COMPOSTER);p.block(-3,1,2,Blocks.FLOWER_POT);p.block(3,1,1,Blocks.BARREL);p.block(3,1,2,Blocks.CAULDRON);p.block(3,2,1,Blocks.BREWING_STAND);}
            case TRAVELER->{p.bed(w-1,bz,m.bed);p.block(-3,1,1,Blocks.CRAFTING_TABLE);p.block(-3,1,2,Blocks.BARREL);p.block(3,1,1,Blocks.SMOKER);p.block(3,1,2,Blocks.BARREL);}
            default->throw new IllegalArgumentException("Unsupported venue");
        }
        p.site=new OriginDistricts.Site(b.offset(bx,1,bz),b.offset(bx+1,1,bz),b.offset(0,1,bz),type==GodoneOrigin.Background.FARM?b.offset(2,1,d+2):b.offset(0,1,2));
        return p;
    }

    private static boolean fits(ServerLevel level,SettlementMap map,String town,Plan p){
        var chunks=new HashSet<ChunkPos>();for(var at:p.blocks.keySet())chunks.add(new ChunkPos(at));
        for(var c:chunks)if(level.getChunkSource().getChunkNow(c.x,c.z)==null||map.settlementAt(c).filter(town::equals).isEmpty())return false;
        for(var a:p.blocks.keySet()){
            if(level.isOutsideBuildHeight(a)||!level.getWorldBorder().isWithinBounds(a)||!level.getFluidState(a).isEmpty()||level.getBlockEntity(a)!=null)return false;
            var old=level.getBlockState(a);
            // Only one-layer harmless natural ground cover is replaceable; never excavate player work.
            var ground=p.nativeGrade.get(column(a.getX(),a.getZ()));
            if(!old.isAir()&&!(ground!=null&&a.getY()==ground+1&&NATURAL_GROWTH.contains(old.getBlock())))return false;
        }
        int lx=Integer.MAX_VALUE,ly=Integer.MAX_VALUE,lz=Integer.MAX_VALUE,hx=Integer.MIN_VALUE,hy=Integer.MIN_VALUE,hz=Integer.MIN_VALUE;
        for(var q:p.blocks.keySet()){
            var state=p.blocks.get(q);if(state.isAir())continue;
            lx=Math.min(lx,q.getX());ly=Math.min(ly,q.getY());lz=Math.min(lz,q.getZ());
            hx=Math.max(hx,q.getX());hy=Math.max(hy,q.getY());hz=Math.max(hz,q.getZ());
        }
        return level.getEntities((Entity)null,new AABB(lx,ly,lz,hx+1,hy+1,hz+1),e->!e.isSpectator()).isEmpty();
    }
    private static TradeOriginSites load(CompoundTag root,HolderLookup.Provider registry){
        var data=new TradeOriginSites();
        for(var k:root.getAllKeys()){
            var rows=new ArrayList<OriginDistricts.Site>();
            for(var t:root.getList(k,Tag.TAG_COMPOUND)){
                var n=(CompoundTag)t;
                if(n.contains("Bed",Tag.TAG_LONG)&&n.contains("Born",Tag.TAG_LONG)&&n.contains("Mentor",Tag.TAG_LONG)&&n.contains("Destination",Tag.TAG_LONG))
                    rows.add(new OriginDistricts.Site(BlockPos.of(n.getLong("Bed")),BlockPos.of(n.getLong("Born")),BlockPos.of(n.getLong("Mentor")),BlockPos.of(n.getLong("Destination"))));
            }
            if(!rows.isEmpty())data.entries.put(k,rows);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider registry){
        entries.forEach((key,sites)->{
            var rows=new ListTag();
            for(var s:sites){
                var n=new CompoundTag();n.putLong("Bed",s.bed().asLong());n.putLong("Born",s.born().asLong());
                n.putLong("Mentor",s.mentor().asLong());n.putLong("Destination",s.destination().asLong());rows.add(n);
            }
            if(!rows.isEmpty())root.put(key,rows);
        });
        return root;
    }
}
