package dev.realwalkers.territory;

import net.minecraft.commands.Commands;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Read-only survey of the built capital. Unknown chunks remain unknown; never generates or places blocks. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalInteriorSurvey {
    public record Result(Plan plan,int curtainInteriorChunks,int loaded,int protectedCells,int unavailable,List<Gate> gates){}
    private CapitalInteriorSurvey(){}
    private static Cell chunk(int x,int z){return new Cell(Math.floorDiv(x,16),Math.floorDiv(z,16));}
    private static int x0(Cell c){return c.x()*16;}
    private static int z0(Cell c){return c.z()*16;}
    private static boolean inside(Cell c,CapitalWard.Volume v){
        return v.contains(x0(c)+.01,v.core(),z0(c)+.01)&&v.contains(x0(c)+15.99,v.core(),z0(c)+15.99);
    }
    /** Coarse interior flood: the high built curtain marks immutable chunks including the lintels over gates. */
    static Set<Cell> interior(Cell plaza,Set<Cell> wall,Set<Cell> allowed){
        var found=new LinkedHashSet<Cell>();
        var queue=new ArrayDeque<Cell>();
        if(!allowed.contains(plaza)||wall.contains(plaza))return Set.of();
        found.add(plaza);queue.add(plaza);
        while(!queue.isEmpty()){
            var cell=queue.removeFirst();
            for(var s:Side.values()){
                var next=cell.move(s);
                // Fail closed if the coarse curtain has a real or unresolved break.
                if(!allowed.contains(next))return Set.of();
                if(!wall.contains(next)&&found.add(next))queue.add(next);
            }
        }
        return Collections.unmodifiableSet(found);
    }
    static Optional<Geometry> geometry(ServerLevel level){
        if(!level.getServer().isSameThread())return Optional.empty();
        var ward=CapitalWard.active(level);
        var claims=TerritoryHundredRuntime.claims(level.getServer());
        var road=TerritoryHundredRuntime.roadNetwork(level.getServer());
        if(ward==null||claims.isEmpty()||road.isEmpty())return Optional.empty();
        var claim=claims.getFirst();
        var baseline=VillageCapitalWalls.plan(claim,claims,road.get(),ward,level.getSeed());
        var wall=new HashSet<Cell>();
        for(var p:baseline.blocks().keySet())
            if(p.getY()>=ward.core()+6)wall.add(chunk(p.getX(),p.getZ()));
        var allowed=new HashSet<Cell>();
        for(int x=claim.minX();x<=claim.maxX();x++)for(int z=claim.minZ();z<=claim.maxZ();z++){
            var c=new Cell(x,z);
            if(inside(c,ward))allowed.add(c);
        }
        Cell plaza=chunk(claim.centerX(),claim.centerZ());
        var inner=interior(plaza,wall,allowed);
        if(inner.isEmpty())return Optional.empty();
        return Optional.of(new Geometry(ward,claim,baseline,plaza,inner));
    }
    static record Geometry(CapitalWard.Volume ward,TerritoryHundredPlan.Claim claim,
      VillageCapitalWalls.Blueprint baseline,Cell plaza,Set<Cell> interior){}
    public static Optional<Result> survey(ServerLevel level){
        var shape=geometry(level);if(shape.isEmpty())return Optional.empty();
        var g=shape.get();var survey=new TreeMap<Cell,Survey>();
        for(var c:g.interior()){var row=surveyCell(level,g,c);if(row!=null)survey.put(c,row);}
        return Optional.of(assemble(level,g,survey));
    }
    static Survey surveyCell(ServerLevel level,Geometry g,Cell c){
        var plaza=g.plaza();int floor=g.ward().core()-1;
            var nativeChunk=level.getChunkSource().getChunkNow(c.x(),c.z());
            if(nativeChunk==null)return null;
            boolean obstacle=false;
            int paving=0, centerRoad=0;
            for(int x=0;x<16&&!obstacle;x++)for(int z=0;z<16;z++){
                var base=new BlockPos(x0(c)+x,floor,z0(c)+z);
                var bottom=nativeChunk.getBlockState(base);
                if(!isKnownGround(bottom)||!bottom.getFluidState().isEmpty()){obstacle=true;break;}
                boolean isRoad=isOriginalPaving(bottom);
                if(isRoad)paving++;
                if(x>=4&&x<=11&&z>=4&&z<=11&&(isRoad||bottom.is(Blocks.DIRT_PATH)))centerRoad++;
                for(int h=1;h<=5;h++){
                    var pos=base.above(h);var state=nativeChunk.getBlockState(pos);
                    // Do not pave through buildings, growables, decorations, storage or unfamiliar ground.
                    if(!state.isAir()&&!(state.is(Blocks.SHORT_GRASS)||state.is(Blocks.FERN))){
                        obstacle=true;break;
                    }
                }
                if(obstacle)break;
            }
            var type=obstacle?Use.PROTECTED:c.equals(plaza)&&paving>=96?Use.PLAZA:centerRoad>=20||paving>=12?Use.OLD_STREET:Use.VACANT;
            if(type==Use.PROTECTED)return new Survey(c,type,floor,Set.of());
            var ports=EnumSet.noneOf(Side.class);
            for(var s:Side.values())if(port(level,c,floor,s))ports.add(s);
            return new Survey(c,type,floor,ports);
    }
    static Result assemble(ServerLevel level,Geometry g,Map<Cell,Survey> survey){
        var claim=g.claim();var baseline=g.baseline();var plaza=g.plaza();var inner=g.interior();
        int protectedCells=(int)survey.values().stream().filter(row->row.use()==Use.PROTECTED).count(),loaded=survey.size();
        var fromGates=new ArrayList<Gate>();
        for(var entry:baseline.gates()){
            int sx=entry.alongX()?0:Integer.signum(claim.centerX()-entry.x());
            int sz=entry.alongX()?Integer.signum(claim.centerZ()-entry.z()):0;
            Gate reached=null;
            if(sx!=0||sz!=0)
                for(int steps=1;steps<=40;steps++){
                    var c=chunk(entry.x()+sx*steps,entry.z()+sz*steps);
                    if(!inner.contains(c))continue;
                    var row=survey.get(c);
                    if(row!=null&&row.use()==Use.OLD_STREET)
                        reached=new Gate("gate_"+entry.x()+"_"+entry.z(),c);
                    break; // do not jump across missing or unsurveyed connection cells
                }
            if(reached!=null)fromGates.add(reached);
        }
        var proposed=VillageCapitalInteriorPlan.plan(level.getSeed(),survey.values(),plaza,
            fromGates.size()==baseline.gates().size()?fromGates:List.of(),inner::contains);
        return new Result(proposed,inner.size(),loaded,protectedCells,inner.size()-loaded,List.copyOf(fromGates));
    }
    static boolean isKnownGround(BlockState s){
        return isOriginalPaving(s)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.DIRT_PATH)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.PACKED_MUD);
    }
    static boolean isOriginalPaving(BlockState s){
        return isStoneStreet(s)||s.is(Blocks.SANDSTONE)||s.is(Blocks.SMOOTH_SANDSTONE)||s.is(Blocks.SAND)
            ||s.is(Blocks.OAK_PLANKS)||s.is(Blocks.SPRUCE_PLANKS)||s.is(Blocks.STRIPPED_SPRUCE_LOG);
    }
    static boolean isStoneStreet(BlockState s){
        return s.is(Blocks.STONE_BRICKS)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.COBBLESTONE);
    }
    private static boolean port(ServerLevel l,Cell c,int floor,Side s){
        for(int i=4;i<=12;i++){
            int x=x0(c)+switch(s){case EAST->15;case WEST->0;default->i;};
            int z=z0(c)+switch(s){case SOUTH->15;case NORTH->0;default->i;};
            var p=new BlockPos(x,floor,z);
            if(!isKnownGround(l.getBlockState(p)))return false;
            for(int h=1;h<=3;h++){
                var q=p.above(h);var b=l.getBlockState(q);
                if(!b.getFluidState().isEmpty()||!b.getCollisionShape(l,q).isEmpty())return false;
            }
        }
        return true;
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_capital_survey").requires(s->s.hasPermission(2))
            .executes(c->describe(c.getSource())));
    }
    private static int describe(CommandSourceStack s){
        var result=survey(s.getLevel());
        if(result.isEmpty()){s.sendFailure(Component.literal("原城门、城墙或广场锚点未能核清。没有改存档。"));return 0;}
        var r=result.get();var p=r.plan;
        s.sendSuccess(()->Component.literal("城区只读勘测 "+r.loaded+"/"+r.curtainInteriorChunks+
            " 区块；保护 "+r.protectedCells+"；道路 "+p.roads().size()+"；地块 "+p.lots().size()+"；"+p.status()),false);
        return p.status()==Status.READY&&r.unavailable==0?1:0;
    }
}
