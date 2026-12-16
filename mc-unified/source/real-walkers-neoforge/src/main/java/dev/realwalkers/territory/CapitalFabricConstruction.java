package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;

/** Pure lot packing over a saved native site, then real door routing, then a guarded native build. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalFabricConstruction {
    private CapitalFabricConstruction(){}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TicketType<Long> TICKET=TicketType.create("godone_capital_fabric",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static volatile Result result;
    public record Result(MinecraftServer owner,int houses,int parcels,int footpaths,int originalUnbuilt){}
    public static Result result(MinecraftServer s){var r=result;return r!=null&&r.owner==s?r:null;}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    private record Work(Cell c,Map<BlockPos,BlockState> blocks){}
    private record Edit(BlockPos at,BlockState before,BlockState after){}
    public static int begin(ServerLevel l)throws Exception{
      if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
      var g=CapitalInteriorSurvey.geometry(l).orElseThrow();var data=CapitalConstruction.surveyData(l);
      var rows=data.recover(g,l.getSeed());if(!data.complete||rows.isEmpty())throw new IllegalStateException("No prepared capital");
      var v1=CapitalInteriorSurvey.assemble(l,g,rows);var oldRoute=new TreeSet<Cell>();v1.plan().gatePaths().values().forEach(oldRoute::addAll);
      var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),oldRoute);
      var city=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),v1.gates(),g.interior()::contains,palace);
      var sites=CapitalDistrictLayout.sites(city,rows,palace,l.getSeed());
      var protectedCells=new HashSet<Cell>();var occupied=new HashSet<Cell>();var arterial=new TreeSet<Cell>();var existingPortals=new ArrayList<CapitalPavedNetwork.Access>();
      Cell farm=null;for(var s:sites){
          occupied.addAll(s.parcels());if(s.place()==Place.FARM)farm=s.anchor();
          if(s.place()==Place.FARM||s.place()==Place.BATH||s.place()==Place.PUBLIC_COURT||s.place()==Place.MARKET||s.place()==Place.GUARDHOUSE||s.place()==Place.PRISON)
             protectedCells.addAll(s.parcels());
          if(s.blueprint()==null)continue;
          for(var e:s.blueprint().entrances()){
             var p=new P(s.anchor().x()*16+e.approach().x(),s.anchor().z()*16+e.approach().z());
             existingPortals.add(new CapitalPavedNetwork.Access(p,s.facing()));
             if(s.place()==Place.MARKET)arterial.add(p.step(s.facing()).chunk());
          }
      }
      protectedCells.addAll(palace.grounds());for(var a:CapitalGardenCourts.plan(rows,city,occupied,g.plaza(),farm,l.getSeed()))protectedCells.add(a.land());
      for(var t:rows.values())if(t.use()==Use.PROTECTED||t.use()==Use.PLAZA)protectedCells.add(t.cell());
      arterial.add(palace.approach());
      var pavement=CapitalPavedNetwork.make(city,g.plaza(),existingPortals,arterial);
      var gates=CapitalAuxiliaryGates.gates(l);
      var guards=new HashSet<P>();
      for(var gate:gates)for(int x=gate.x()-12;x<=gate.x()+12;x++)for(int z=gate.z()-27;z<=gate.z()+27;z++)guards.add(new P(x,z));
      for(var gate:g.baseline().gates())for(int x=gate.x()-25;x<=gate.x()+25;x++)for(int z=gate.z()-13;z<=gate.z()+13;z++)guards.add(new P(x,z));
      var j=new Job(l,g,pavement,protectedCells,guards);JOBS.put(l.getServer(),j);
      LOG.info("GODONE_FABRIC_SURVEY chunks={} reserved={}",g.interior().size(),protectedCells.size());
      return g.interior().size();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
      var j=JOBS.get(e.getServer());if(j==null)return;
      try{if(j.tick()){j.release();JOBS.remove(e.getServer());}}
      catch(Exception ex){j.release();JOBS.remove(e.getServer());LOG.error("GODONE_FABRIC_STOP stage="+j.phase+" chunk="+j.index,ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.release();}
    private static final class Job {
      final ServerLevel level;final CapitalInteriorSurvey.Geometry city;final CapitalPavedNetwork.Paving prior;
      final Set<Cell> protectedCells;final Set<P> guards;final int floor;
      final BitSet walk=new BitSet(),headroom=new BitSet(),reserved=new BitSet(),network=new BitSet();
      final CapitalUrbanFabric.Grid grid;
      final ArrayDeque<Cell> scan;final Set<Cell> tickets=new HashSet<>();final Set<P> oldDoorFronts=new HashSet<>();
      List<Work> work;CapitalUrbanFabric.Plan built;int index,phase,wait,changes,unbuilt;
      Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,CapitalPavedNetwork.Paving p,Set<Cell> safes,Set<P> guards){
         level=l;city=g;prior=p;protectedCells=safes;this.guards=guards;floor=g.ward().core()-1;
         int minX=g.interior().stream().mapToInt(Cell::x).min().orElseThrow()*16,minZ=g.interior().stream().mapToInt(Cell::z).min().orElseThrow()*16;
         int maxX=(g.interior().stream().mapToInt(Cell::x).max().orElseThrow()+1)*16,maxZ=(g.interior().stream().mapToInt(Cell::z).max().orElseThrow()+1)*16;
         grid=new CapitalUrbanFabric.Grid(minX,minZ,maxX-minX,maxZ-minZ,g.interior(),walk,headroom,reserved,network);
         scan=new ArrayDeque<>(g.interior().stream().sorted().toList());
      }
      void hold(Cell c){if(!tickets.add(c))return;var p=new ChunkPos(c.x(),c.z());level.getChunkSource().addRegionTicket(TICKET,p,0,p.toLong());}
      void drop(Cell c){if(!tickets.remove(c))return;var p=new ChunkPos(c.x(),c.z());level.getChunkSource().removeRegionTicket(TICKET,p,0,p.toLong());}
      void release(){for(var c:List.copyOf(tickets))drop(c);}
      boolean tick()throws Exception{
         if(phase==0){
            if(scan.isEmpty()&&tickets.isEmpty()){
               sealRoads();
               built=CapitalUrbanFabric.plan(grid,level.getSeed(),164);
               work=compile(built);
               LOG.info("GODONE_FABRIC_PLAN originalUnbuilt={} packed={} houses={} rejected={} lanes={} editedChunks={}",unbuilt,built.initiallyPacked(),built.houses().size(),built.rejected(),built.narrowedLanes().size(),work.size());
               index=0;phase=1;return false;
            }
            while(tickets.size()<4&&!scan.isEmpty())hold(scan.removeFirst());
            var changed=false;
            for(var c:List.copyOf(tickets)){
                if(!see(c))continue;drop(c);changed=true;
            }
            timeout(changed);
            return false;
         }
         if(index>=work.size()){
             if(phase==1){index=0;phase=2;LOG.info("GODONE_FABRIC_PREFLIGHT parcels={}",work.size());return false;}
             level.getServer().saveEverything(true,false,true);
             CapitalBuildPipeline.completed(level,CapitalBuildPipeline.Stage.LOT_FIRST_FABRIC);
             result=new Result(level.getServer(),built.houses().size(),(int)built.houses().stream().map(CapitalUrbanFabric.Lot::origin).distinct().count(),built.narrowedLanes().size(),unbuilt);
             LOG.info("GODONE_FABRIC_SAVED houses={} lots={} laneBlocks={} changed={}",result.houses,result.parcels,result.footpaths,changes);
             return true;
         }
         var w=work.get(index);hold(w.c);
         if(level.getChunkSource().getChunkNow(w.c.x(),w.c.z())==null){timeout(false);return false;}
         timeout(true);
         var edits=guarded(w);
         if(phase==2){write(edits);changes+=edits.size();}
         index++;drop(w.c);return false;
      }
      void timeout(boolean avance){if(avance)wait=0;else if(++wait>600)throw new IllegalStateException("Capital chunk did not become available");}
      boolean see(Cell c){
         var chunk=level.getChunkSource().getChunkNow(c.x(),c.z());if(chunk==null)return false;
         int roof=0;
         var p=new BlockPos.MutableBlockPos();
         for(int i=0;i<16;i++)for(int j=0;j<16;j++){
            int x=16*c.x()+i,z=16*c.z()+j;int n=grid.index(x,z);p.set(x,floor,z);
            var low=chunk.getBlockState(p);
            boolean dry=low.getFluidState().isEmpty()&&solidGround(low);
            p.setY(floor+1);var feet=chunk.getBlockState(p);
            p.setY(floor+2);var eyes=chunk.getBlockState(p);
            if(dry&&open(feet)&&open(eyes))walk.set(n);
            boolean free=dry&&open(feet)&&open(eyes);
            for(int h=3;h<=19;h++){
                p.setY(floor+h);
                if(!chunk.getBlockState(p).isAir()){free=false;roof++;}
            }
            if(free)headroom.set(n);
            var a=new P(x,z);
            if(protectedCells.contains(c)||guards.contains(a)||prior.ground().containsKey(a))reserved.set(n);
            if(prior.ground().containsKey(a)&&walk.get(n))network.set(n);
            if(feet.getBlock() instanceof DoorBlock&&feet.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER){
               var d=feet.getValue(DoorBlock.FACING); int dx=d.getStepX(),dz=d.getStepZ();
               // Both sides are kept clear: a closed door or an inner courtyard can face either way.
               oldDoorFronts.add(new P(x+dx,z+dz));oldDoorFronts.add(new P(x-dx,z-dz));
               for(int k=-2;k<=4;k++)for(int width=-1;width<=1;width++){
                   var q=grid.index(x+dx*k+dz*width,z+dz*k+dx*width);if(q>=0)reserved.set(q);
               }
            }
         }
         if(roof<45)unbuilt++;
         return true;
      }
      void sealRoads(){
         // Guard outlying optional decorations while allowing only the existing connected district's roads as destinations.
         var visited=new BitSet(grid.width()*grid.depth());var q=new ArrayDeque<P>();
         var b=new P(city.plaza().x()*16+8,city.plaza().z()*16+8);
         if(!grid.walk(b)){
            b=prior.ground().keySet().stream().filter(grid::walk).min(Comparator.comparingInt(x->CapitalOrganicStreets.distance(x.chunk(),city.plaza()))).orElseThrow();
         }
         q.add(b);visited.set(grid.index(b));
         while(!q.isEmpty()){
            var p=q.removeFirst();
            for(var s:Side.values()){var n=p.step(s);int i=grid.index(n);if(i>=0&&walk.get(i)&&!visited.get(i)){visited.set(i);q.add(n);}}
         }
         network.and(visited);
         var bare=new BitSet();
         for(var door:oldDoorFronts){
             var path=CapitalUrbanFabric.find(grid,bare,network,door,20);
             for(var p:path)reserved.set(grid.index(p));
         }
      }
      List<Work> compile(CapitalUrbanFabric.Plan p)throws Exception{
         var chunks=new TreeMap<Cell,Map<BlockPos,BlockState>>();
         var cache=new HashMap<String,BlockState>();
         for(var lot:p.houses()){
            var form=switch(lot.form()){
              case LONG->CapitalLaneHouseBlueprint.Kind.SLIM_5X12;case SHOP->CapitalLaneHouseBlueprint.Kind.SHOP_6X10;case CORNER->CapitalLaneHouseBlueprint.Kind.CORNER_7X9;
            };
            var facing=VillageCapitalBlueprints.Facing.valueOf(lot.front().name());
            var shape=CapitalLaneHouseBlueprint.build(form,facing,lot.shade());
            if(shape.width()!=lot.width()||shape.depth()!=lot.depth())throw new IllegalStateException("Rotated footprint mismatch");
            var door=shape.entrances().getFirst().approach();
            if(!new P(lot.x()+door.x(),lot.z()+door.z()).step(lot.front()).equals(lot.porch()))
               throw new IllegalStateException("Door misplaced: "+lot);
            for(var u:shape.cells()){
               var at=u.pos();var w=new BlockPos(lot.x()+at.x(),floor+at.y(),lot.z()+at.z());
               var state=cache.get(u.blockState());
               if(state==null){state=BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK),u.blockState(),false).blockState();
                    cache.put(u.blockState(),state);}
               var prev=chunks.computeIfAbsent(lot.origin(),k->new LinkedHashMap<>()).put(w,state);
               if(prev!=null)throw new IllegalStateException("Overlapping row-house footprints "+w);
            }
         }
         for(var pt:p.narrowedLanes()){
            if(prior.ground().containsKey(pt))continue;
            var w=new BlockPos(pt.x(),floor,pt.z());
            chunks.computeIfAbsent(pt.chunk(),k->new LinkedHashMap<>()).putIfAbsent(w,Blocks.STONE_BRICKS.defaultBlockState());
         }
         var out=new ArrayList<Work>();for(var e:chunks.entrySet())out.add(new Work(e.getKey(),e.getValue()));
         return List.copyOf(out);
      }
      List<Edit> guarded(Work w){
         var out=new ArrayList<Edit>();
         for(var q:w.blocks.entrySet()){
             var p=q.getKey();var next=q.getValue();var old=level.getBlockState(p);
             if(old.equals(next))continue;
             if(!city.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5)||!city.interior().contains(w.c))
                 throw new IllegalStateException("Infill outside its lot "+p);
             if(level.getBlockEntity(p)!=null|| (p.getY()==floor?!solidGround(old):!open(old)))
                 throw new IllegalStateException("Saved property would be changed "+p+" "+old);
             out.add(new Edit(p,old,next));
         }
         out.sort(Comparator.comparingInt(e->e.at.getY()));
         return out;
      }
      void write(List<Edit> edits){
         int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE,n=0;
         try{for(var e:edits){if(!level.setBlock(e.at,e.after,flags))throw new IllegalStateException("Cannot build "+e.at);n++;}}
         catch(RuntimeException ex){for(int i=n-1;i>=0;i--){var e=edits.get(i);level.setBlock(e.at,e.before,flags);}throw ex;}
         changes+=edits.size();
      }
    }
    private static boolean open(BlockState s){return s.isAir()||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.FERN);}
    private static boolean solidGround(BlockState s){return CapitalInteriorSurvey.isKnownGround(s)||s.is(Blocks.BRICKS)||s.is(Blocks.COBBLED_DEEPSLATE);}
}
