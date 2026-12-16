package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;

/** Medieval amenities are placed where people actually use them: bath entrances, market, corners and approach verges. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalCityLife {
    private CapitalCityLife(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TicketType<Long> TICKET=TicketType.create("godone_capital_civic_life",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static volatile Result result;
    public record Result(MinecraftServer server,Cell bath,Cell court,int lamps,int flowerbeds,int sculptures,int changed){}
    public static Result result(MinecraftServer s){var r=result;return r!=null&&r.server==s?r:null;}
    private record Work(Cell cell,Map<BlockPos,BlockState> expected,Map<BlockPos,BlockState> after,String label,boolean optional){}
    private record Change(BlockPos p,BlockState old,BlockState after){}
    @SubscribeEvent public static void command(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_capital_citylife").requires(s->s.hasPermission(2))
         .executes(c->{try{return start(c.getSource().getLevel());}catch(Exception ex){
             c.getSource().sendFailure(net.minecraft.network.chat.Component.literal(ex.getMessage()));return 0;}}));
    }
    public static int start(ServerLevel l)throws Exception{
        if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();var data=CapitalConstruction.surveyData(l);var rows=data.recover(g,l.getSeed());
        if(!data.complete||rows.isEmpty())throw new IllegalStateException("No built capital");
        var legacy=CapitalInteriorSurvey.assemble(l,g,rows);var oldTrade=new TreeSet<Cell>();legacy.plan().gatePaths().values().forEach(oldTrade::addAll);
        var royal=CapitalOrganicStreets.selectPalace(rows,g.plaza(),oldTrade);
        var plan=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),legacy.gates(),g.interior()::contains,royal);
        var sites=CapitalDistrictLayout.sites(plan,rows,royal,l.getSeed());
        var bath=sites.stream().filter(s->s.place()==Place.BATH).findFirst().orElseThrow();
        var court=sites.stream().filter(s->s.place()==Place.PUBLIC_COURT).findFirst().orElseThrow();
        var market=sites.stream().filter(s->s.place()==Place.MARKET).findFirst().orElseThrow();
        int y=g.ward().core()-1;
        var jobs=new ArrayList<Work>();
        var cache=new HashMap<String,BlockState>();
        var previous=blocks(l,cache,bath.anchor(),y,bath.blueprint(),0,0);
        var spring=blocks(l,cache,bath.anchor(),y,CapitalBathCourtyard.build(VillageCapitalBlueprints.Facing.valueOf(bath.facing().name())),0,0);
        var demolition=new LinkedHashMap<BlockPos,BlockState>();
        for(var p:previous.keySet())if(!spring.containsKey(p)&&p.getY()>=y)
           demolition.put(p,p.getY()==y?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState());
        demolition.putAll(spring);
        jobs.add(new Work(bath.anchor(),previous,demolition,"Bath",false));
        addStonework(l,cache,jobs,court,market,y);
        var portals=new ArrayList<CapitalPavedNetwork.Access>();var occupied=new HashSet<Cell>();var destinations=new TreeSet<Cell>();destinations.add(royal.approach());
        Cell farm=null;
        for(var s:sites){
            occupied.addAll(s.parcels());if(s.place()==Place.FARM)farm=s.anchor();
            if(s.blueprint()==null)continue;
            for(var e:s.blueprint().entrances()){
                var p=new P(s.anchor().x()*16+e.approach().x(),s.anchor().z()*16+e.approach().z());
                portals.add(new CapitalPavedNetwork.Access(p,s.facing()));
                if(s.place()==Place.MARKET)destinations.add(p.step(s.facing()).chunk());
            }
        }
        for(var park:CapitalGardenCourts.plan(rows,plan,occupied,g.plaza(),farm,l.getSeed())){
            var c=park.land();var s=park.facing();
            var p=new P(c.x()*16+8+s.dx*(s.dx>0?7:8),c.z()*16+8+s.dz*(s.dz>0?7:8));
            portals.add(new CapitalPavedNetwork.Access(p,s));
        }
        var ribbon=CapitalPavedNetwork.make(plan,g.plaza(),portals,destinations);
        var chosen=new ArrayList<P>();
        var verge=new TreeSet<P>(Comparator.comparingInt(P::x).thenComparingInt(P::z));
        for(var it:ribbon.ground().entrySet())if(it.getValue()==CapitalPavedNetwork.Surface.BRICK||it.getValue()==CapitalPavedNetwork.Surface.SETTS)
            for(var side:Side.values()){
                var p=it.getKey().step(side).step(side);
                if(plan.roads().containsKey(p.chunk())&&!ribbon.ground().containsKey(p))verge.add(p);
            }
        int lamps=0,beds=0;
        for(var p:verge){
            long h=CapitalOrganicStreets.noise(l.getSeed()^p.x()*17L^p.z(),p.chunk());
            if(Math.floorMod(h,13)>4&&!ribbon.arterials().contains(p.chunk()))continue;
            if(chosen.stream().anyMatch(q->CapitalExitPlan.distance(q,p)<12))continue;
            if(lamps>=42)break;
            boolean mixed=Math.floorMod(h,3)==0;
            var placed=new LinkedHashMap<BlockPos,BlockState>();
            placed.put(at(p,y),Blocks.STONE_BRICKS.defaultBlockState());
            placed.put(at(p,y+1),Blocks.STONE_BRICK_WALL.defaultBlockState());
            placed.put(at(p,y+2),Blocks.DARK_OAK_FENCE.defaultBlockState());
            placed.put(at(p,y+3),Blocks.LANTERN.defaultBlockState());
            jobs.add(new Work(p.chunk(),Map.of(),placed,"Lamp",true));lamps++;chosen.add(p);
            if(mixed&&beds<18){
                for(var side:Side.values()){
                    var q=p.step(side).step(side);
                    if(!q.chunk().equals(p.chunk())||ribbon.ground().containsKey(q)||
                       Arrays.stream(Side.values()).anyMatch(d->ribbon.ground().containsKey(q.step(d))))continue;
                    var detail=new LinkedHashMap<BlockPos,BlockState>();
                    detail.put(at(q,y),Blocks.ROOTED_DIRT.defaultBlockState());
                    detail.put(at(q,y+1),Math.floorMod(h,5)==0?Blocks.AZALEA.defaultBlockState():Blocks.POPPY.defaultBlockState());
                    jobs.add(new Work(q.chunk(),Map.of(),detail,"Planter",true));beds++;break;
                }
            }
        }
        // Food crates and hanging lanterns stay inside the public market, away from the carriageway.
        var marketProps=new LinkedHashMap<BlockPos,BlockState>();
        int x=market.anchor().x()*16,z=market.anchor().z()*16;
        for(int k=0;k<3;k++){var at=new BlockPos(x+2+k,y+1,z+2);marketProps.put(at,Blocks.HAY_BLOCK.defaultBlockState());}
        jobs.add(new Work(market.anchor(),Map.of(),marketProps,"Market props",true));
        JOBS.put(l.getServer(),new Job(l,g,jobs,bath.anchor(),court.anchor()));
        LOG.info("GODONE_CITYLIFE_PLAN hotSpring={} court={} parks={} lightCandidates={} plantCandidates={}",bath.anchor(),court.anchor(),
            g.plaza(),lamps,beds);
        return jobs.size();
    }
    private static void addStonework(ServerLevel l,Map<String,BlockState> cache,List<Work> jobs,
         CapitalDistrictLayout.Site court,CapitalDistrictLayout.Site market,int y)throws Exception{
        // Decorative relief sits beside the court's stone monument, never across its public approach.
        var f=VillageCapitalBlueprints.Facing.valueOf(court.facing().name());
        var main=blocks(l,cache,court.anchor(),y,CapitalCivicStonework.build(CapitalCivicStonework.Kind.CIVIC_SENTINEL,f),4,4);
        var reliefPlan=CapitalCivicStonework.build(CapitalCivicStonework.Kind.HERALDIC_RELIEF,f);
        var relief=blocks(l,cache,court.anchor(),y,reliefPlan,reliefPlan.width()==7?5:12,reliefPlan.width()==7?12:4);
        var combined=new LinkedHashMap<BlockPos,BlockState>(main);combined.putAll(relief);
        jobs.add(new Work(court.anchor(),Map.of(),combined,"Stonework",false));
    }
    private static Map<BlockPos,BlockState> blocks(ServerLevel l,Map<String,BlockState> cache,Cell c,int floor,VillageCapitalBlueprints.Blueprint b,int dx,int dz)throws Exception{
        var out=new LinkedHashMap<BlockPos,BlockState>();for(var t:b.cells()){
            var s=cache.get(t.blockState());if(s==null){
                s=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),t.blockState(),false).blockState();cache.put(t.blockState(),s);
            }
            var p=t.pos();out.put(new BlockPos(c.x()*16+p.x()+dx,floor+p.y(),c.z()*16+p.z()+dz),s);
        }
        return out;
    }
    private static BlockPos at(P p,int y){return new BlockPos(p.x(),y,p.z());}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=JOBS.get(e.getServer());if(j==null)return;
        try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
        catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_CITYLIFE_STOP step="+j.i,ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
    private static final class Job {
        final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final List<Work> units;final Cell bath,court;
        ChunkPos ticket;int i,wait,changed,lamps,beds,statues;boolean check=true;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Work> u,Cell b,Cell c){this.l=l;this.g=g;units=u;bath=b;court=c;}
        void drop(){if(ticket!=null){l.getChunkSource().removeRegionTicket(TICKET,ticket,0,ticket.toLong());ticket=null;}}
        boolean tick(){
            if(i>=units.size()){
                if(check){check=false;i=0;LOG.info("GODONE_CITYLIFE_PREFLIGHT units={}",units.size());return false;}
                l.getServer().saveEverything(true,false,true);
                result=new Result(l.getServer(),bath,court,lamps,beds,statues,changed);
                CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.CITY_LIFE);
                LOG.info("GODONE_CITYLIFE_SAVED bath={} court={} lamps={} flowers={} sculptures={} blocks={}",bath,court,lamps,beds,statues,changed);
                return true;
            }
            var unit=units.get(i);
            if(ticket==null){ticket=new ChunkPos(unit.cell.x(),unit.cell.z());l.getChunkSource().addRegionTicket(TICKET,ticket,0,ticket.toLong());}
            if(l.getChunkSource().getChunkNow(ticket.x,ticket.z)==null){if(++wait>600)throw new IllegalStateException("Chunk load timeout");return false;}
            wait=0;var changes=new ArrayList<Change>();int floor=g.ward().core()-1;
            boolean valid=true;
            for(var entry:unit.after.entrySet()){
                var p=entry.getKey();var old=l.getBlockState(p);var after=entry.getValue();
                if((p.getX()>>4)!=unit.cell.x()||(p.getZ()>>4)!=unit.cell.z()||
                    !g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))throw new IllegalStateException("Amenity footprint exceeds its lot "+unit.label+" "+p);
                if(old.equals(after))continue;
                var expected=unit.expected.get(p);var tile=l.getBlockEntity(p);
                boolean replace=expected!=null&&(expected.equals(old)||old.is(expected.getBlock())&&(old.getBlock() instanceof net.minecraft.world.level.block.DoorBlock||
                    old.getBlock() instanceof net.minecraft.world.level.block.BedBlock));
                if(!replace){
                    replace=p.getY()==floor?CapitalInteriorSurvey.isKnownGround(old)||old.is(Blocks.BRICKS)||old.is(Blocks.COARSE_DIRT):
                        old.isAir()||old.is(Blocks.SHORT_GRASS)||old.is(Blocks.FERN);
                }
                if(!replace||(tile instanceof Container con&&!con.isEmpty())||(tile!=null&&expected==null)){
                    valid=false;
                    if(!unit.optional)throw new IllegalStateException("Protected property at "+p+" "+old+" under "+unit.label);
                    break;
                }
                changes.add(new Change(p,old,after));
            }
            if(valid&&!check){
                // Solid bowl and support blocks first, then native water/waterlogged stairs.
                changes.sort(Comparator.comparingInt((Change c)->!c.after.getFluidState().isEmpty()?2:c.after.isAir()?0:1)
                  .thenComparingInt(c->c.after.isAir()?-c.p.getY():c.p.getY()).thenComparing(Change::p));
                int n=0,flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
                try{for(var c:changes){if(!l.setBlock(c.p,c.after,flags))throw new IllegalStateException("Cannot place "+c.p);n++;}}
                catch(RuntimeException ex){for(int k=n-1;k>=0;k--){var c=changes.get(k);l.setBlock(c.p,c.old,flags);}throw ex;}
                changed+=changes.size();
                switch(unit.label){case "Lamp"->lamps++;case "Planter"->beds++;case "Stonework"->statues+=2;}
            }
            i++;drop();return false;
        }
    }
}
