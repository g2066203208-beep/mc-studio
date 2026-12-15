import dev.realwalkers.city.*;
import java.util.*;
class InnerWallCheck {
    public static void main(String[] args) {
        var p=InnerCityWall.plan(-8,-8,q->q.x()>=-7&&q.x()<=6&&q.z()>=-7&&q.z()<=6,
            (x,z)->new InnerCityWall.Ground(64+Math.floorDiv(x,10),true)).orElseThrow();
        if(p.rim().size()!=2*p.width()+2*p.depth()-4 || p.rim().stream().filter(InnerCityWall.Column::gate).count()!=5 ||
                Math.floorMod(p.x(),16)!=1 || Math.floorMod(p.z(),16)!=1 ||
                Math.floorMod(p.x()+p.width()-1,16)!=14 || Math.floorMod(p.z()+p.depth()-1,16)!=14 ||
                p.rim().stream().map(c->List.of(c.x(),c.z())).distinct().count()!=p.rim().size())
            throw new AssertionError("wall ring, inset or gate");
        if(InnerCityWall.plan(0,0,q->q.x()!=0||q.z()!=0,(x,z)->new InnerCityWall.Ground(64,true))
                .stream().anyMatch(v->v.x()<=0 && v.x()+v.width()>0 && v.z()<=0 && v.z()+v.depth()>0))
            throw new AssertionError("hole in the interior");
        if(InnerCityWall.plan(0,0,q->true,(x,z)->new InnerCityWall.Ground(64,false)).isPresent())
            throw new AssertionError("unsafe sites must not build");
        var mods=CityChunkModules.partition(p.rim(),InnerCityWall.Column::x,InnerCityWall.Column::z);
        if(mods.stream().mapToInt(m->m.pieces().size()).sum()!=p.rim().size() ||
           mods.stream().anyMatch(m->m.pieces().stream().anyMatch(c->(c.x()>>4)!=m.chunk().x()||(c.z()>>4)!=m.chunk().z())))
            throw new AssertionError("chunk batching");
        if(TradePavingPlan.modules(List.of(
                new TradePavingPlan.Paver(new RoadSurfacePlanner.Point(-1,0),64,false),
                new TradePavingPlan.Paver(new RoadSurfacePlanner.Point(0,0),64,false))).size()!=2)
            throw new AssertionError("road seam partition");
        var square=new HashSet<CityPlanner.Point>();
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++)square.add(new CityPlanner.Point(x,z));
        var centre=new CityPlanner.Point(0,0);square.remove(centre);
        var outline=ExteriorWallModules.outline(square).orElseThrow();
        if(outline.orderedExterior().size()!=20||outline.hasCompleteLegalInterior()||
           !outline.enclosedUnclaimed().equals(Set.of(centre)))
            throw new AssertionError("enclaves must not become wall rings or legal interior");
        for(var f:outline.orderedExterior()) for(int i=0;i<16;i++){
            var q=f.blockAt(i,1);
            if((q.x()>>4)!=f.chunk().x()||(q.z()>>4)!=f.chunk().z())throw new AssertionError("wall projection left its owner's chunk");
        }
        square.add(centre);
        if(!ExteriorWallModules.outline(square).orElseThrow().hasCompleteLegalInterior())
            throw new AssertionError("full legal interior");
        var band=ExteriorWallModules.footprint(square).orElseThrow();
        if(band.stream().flatMap(m->m.pieces().stream()).anyMatch(q->!square.contains(new CityPlanner.Point(q.x()>>4,q.z()>>4))))
            throw new AssertionError("footprint extends outside claim");
        var good=band.stream().flatMap(m->m.pieces().stream()).map(q->new ExteriorWallBuildPlan.Surface(q,64,true,true)).toList();
        var design=ExteriorWallBuildPlan.design(band,good,null);
        if(!"DESIGN_READY".equals(design.status())||design.batches().stream().flatMap(m->m.pieces().stream()).filter(ExteriorWallBuildPlan.Wall::gateway).count()!=5)
            throw new AssertionError("exterior safe design and gate");
        if(!ExteriorWallBuildPlan.design(band,good.subList(1,good.size()),null).batches().isEmpty())
            throw new AssertionError("incomplete survey cannot release partial modules");
        System.out.println("Inner wall: inset on negative chunks, closed single footprint, one gate, unsafe ground rejected");
    }
}
