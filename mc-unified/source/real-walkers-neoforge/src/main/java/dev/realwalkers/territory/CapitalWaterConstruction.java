package dev.realwalkers.territory;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import static dev.realwalkers.territory.CapitalWaterWorks.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

final class CapitalWaterConstruction {
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private CapitalWaterConstruction(){}
    private static class Marks extends SavedData{
        final EnumMap<Kind,BlockPos> places=new EnumMap<>(Kind.class);
        static final Factory<Marks> FACTORY=new Factory<>(Marks::new,Marks::load,null);
        static Marks load(CompoundTag t,HolderLookup.Provider p){
            var a=new Marks();for(var k:Kind.values())if(t.contains(k.name()))a.places.put(k,BlockPos.of(t.getLong(k.name())));return a;
        }
        public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            places.forEach((k,a)->t.putLong(k.name(),a.asLong()));return t;
        }
    }
    static int begin(ServerLevel l){
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();var d=CapitalConstruction.surveyData(l);var rows=d.recover(g,l.getSeed());
        if(!d.complete||rows.isEmpty())return 0;
        var data=l.getDataStorage().computeIfAbsent(Marks.FACTORY,"godone_capital_waterworks");
        var old=CapitalInteriorSurvey.assemble(l,g,rows);
        var trade=new HashSet<Cell>();old.plan().gatePaths().values().forEach(trade::addAll);
        var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),trade);
        var city=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),old.gates(),g.interior()::contains,palace);
        var excluded=new HashSet<Cell>(city.roads().keySet());excluded.addAll(palace.grounds());excluded.add(g.plaza());
        var occupied=new HashSet<Cell>();Cell farm=null;
        for(var s:CapitalDistrictLayout.sites(city,rows,palace,l.getSeed())){
            occupied.addAll(s.parcels());
            excluded.addAll(s.parcels());
            if(s.place()==Place.FARM)farm=s.anchor();
        }
        for(var park:CapitalGardenCourts.plan(rows,city,occupied,g.plaza(),farm,l.getSeed()))excluded.add(park.land());
        rows.values().stream().filter(r->r.use()==Use.PROTECTED).forEach(r->excluded.add(r.cell()));
        var gates=new ArrayList<>(g.baseline().gates());gates.addAll(CapitalAuxiliaryGates.gates(l));
        // Also keep auxiliary approach strips out of basin excavation.
        for(var c:g.interior())for(var gate:gates)
            if(gate.alongX()?Math.abs(c.x()-(gate.x()>>4))<=1&&Math.abs(c.z()-(gate.z()>>4))<=4:
                            Math.abs(c.z()-(gate.z()>>4))<=1&&Math.abs(c.x()-(gate.x()>>4))<=4)excluded.add(c);
        for(var spot:CapitalCivicConstruction.saved(l).values())excluded.add(new Cell(spot.x(),spot.z()));
        Predicate<BlockPos> reserve=p->{
            var c=cell(p);if(!g.interior().contains(c)||excluded.contains(c))return true;
            for(var q:data.places.values())if(Math.abs(p.getX()-q.getX())<=15&&Math.abs(p.getZ()-q.getZ())<=20)return true;
            return false;
        };
        int y=g.ward().core();var policy=new CapitalWaterWorksNative.TerrainPolicy((p,s)->p.getY()==y-1&&!reserve.test(p),
            (p,s)->false);
        Predicate<BlockPos> road=p->{
            var r=city.roads().get(cell(p));
            if(r==null||r.clearWidth()<7||p.getY()!=y)return false;
            var s=l.getBlockState(p.below());
            return s.is(Blocks.BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.STONE_BRICKS)||s.is(Blocks.SMOOTH_STONE);
        };
        var hub=new BlockPos(g.plaza().x()*16+8,y,g.plaza().z()*16+8);
        int count=0;
        for(var kind:List.of(Kind.BRIDGED_RIVER,Kind.POND)){
            if(data.places.containsKey(kind))continue;
            for(var face:CapitalWaterWorks.Facing.values()){
                var bp=kind==Kind.POND?pond(7,9,1,face):riverBridge(3,12,1,1,7,face);
                var attempt=CapitalWaterWorksNative.find(l,g.ward(),bp,hub,reserve,road,l.getSeed(),policy);
                if(attempt.plan()==null)continue;
                var result=CapitalWaterWorksNative.applyCapitalStage(l,attempt.plan(),reserve,road,policy);
                if(result.status()==CapitalWaterWorksNative.Status.BUILT){
                    data.places.put(kind,result.plan().origin());data.setDirty();count+=result.edits();
                    l.getServer().saveEverything(true,false,true);
                    LOG.info("GODONE_CAPITAL_WATER_SAVED {} {} edits={}",kind,result.plan().origin(),result.edits());break;
                }
            }
        }
        if(data.places.containsKey(Kind.POND)&&data.places.containsKey(Kind.BRIDGED_RIVER))
            CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.WATERWORKS);
        LOG.info("GODONE_CAPITAL_WATER_STATUS built={} edits={}",data.places,count);return count;
    }
    private static Cell cell(BlockPos p){return new Cell(p.getX()>>4,p.getZ()>>4);}
}
