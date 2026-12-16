package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Single coordinator for all saved capital phases. Other cities/unknown terrain are not touched. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalBuildPipeline {
    private CapitalBuildPipeline(){}
    public enum Stage { BASE, ORGANIC_STREETS, PUBLIC_REALM, DENSITY_AND_GATES, CITY_LIFE, GRAND_DISTRICTS, LOT_FIRST_FABRIC, STONE_THRESHOLDS, VEHICLE_STREETS, MARKET_SQUARE, CIVIC_LANDMARKS, WATERWORKS, MINOR_STREETS }
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final Map<MinecraftServer,EnumSet<Stage>> ATTEMPTED=new IdentityHashMap<>();
    private static final String KEY="godone_capital_pipeline";
    static void completed(ServerLevel l,Stage stage){
        var d=l.getDataStorage().computeIfAbsent(Data.FACTORY,KEY);
        d.advance(stage);
        l.getDataStorage().save();
    }
    static void retry(MinecraftServer s){ATTEMPTED.remove(s);}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){ATTEMPTED.remove(e.getServer());}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(Boolean.getBoolean("godone.qa.manualCapital"))return;
        var s=e.getServer();if(s.getTickCount()<80||s.getTickCount()%40!=0)return;
        var l=s.overworld();if(l.players().isEmpty())return;
        var d=l.getDataStorage().computeIfAbsent(Data.FACTORY,KEY);
        var survey=CapitalConstruction.surveyData(l);
        if(!d.has(Stage.BASE)&&survey.complete)d.advance(Stage.BASE);
        // Upgrade legacy cities conservatively: saved auxiliary portals and intact entrance arch
        // prove the former street and paving phases preceded that migration.
        if(!d.has(Stage.PUBLIC_REALM)&&!CapitalAuxiliaryGates.gates(l).isEmpty()){
            d.advance(Stage.ORGANIC_STREETS);d.advance(Stage.PUBLIC_REALM);
        }
        if(busy(s))return;
        var attempted=ATTEMPTED.computeIfAbsent(s,k->EnumSet.noneOf(Stage.class));
        var stage=d.has(Stage.STONE_THRESHOLDS)?List.of(Stage.MARKET_SQUARE,Stage.CIVIC_LANDMARKS,Stage.WATERWORKS,Stage.VEHICLE_STREETS,Stage.MINOR_STREETS)
            .stream().filter(x->!d.has(x)&&!attempted.contains(x)).findFirst():d.next();
        if(stage.isEmpty()||attempted.contains(stage.get()))return;
        try{
            if(stage.get()==Stage.BASE&&!readyOriginalWall(l))return;
            attempted.add(stage.get());
            int queued=switch(stage.get()){
                case BASE->CapitalConstruction.start(l,true);
                case ORGANIC_STREETS->CapitalRebuild.start(l,true);
                case PUBLIC_REALM->CapitalStreetscape.begin(l);
                case DENSITY_AND_GATES->CapitalDensityExpansion.begin(l);
                case CITY_LIFE->CapitalCityLife.start(l);
                case GRAND_DISTRICTS->CapitalMasonryQuarter.begin(l);
                case LOT_FIRST_FABRIC->CapitalFabricConstruction.begin(l);
                case STONE_THRESHOLDS->CapitalStonesetFinish.begin(l);
                case VEHICLE_STREETS->CapitalCarriageConstruction.begin(l);
                case MARKET_SQUARE->CapitalCivicSquareFinish.begin(l);
                case CIVIC_LANDMARKS->CapitalCivicConstruction.begin(l);
                case WATERWORKS->CapitalWaterConstruction.begin(l);
                case MINOR_STREETS->CapitalMinorStreetStage.begin(l);
            };
            LOG.info("GODONE_CAPITAL_PIPELINE stage={} queued={}",stage.get(),queued);
        }catch(Exception ex){LOG.error("GODONE_CAPITAL_PIPELINE_BLOCKED stage={}",stage.get(),ex);}
    }
    private static boolean busy(MinecraftServer s){
        return CapitalConstruction.running(s)||CapitalRebuild.running(s)||CapitalStreetscape.running(s)||
               CapitalDensityExpansion.running(s)||CapitalCityLife.running(s)||CapitalMasonryQuarter.running(s)||CapitalFabricConstruction.running(s)||CapitalStonesetFinish.running(s)||CapitalCarriageConstruction.running(s)||CapitalCivicConstruction.running(s)||CapitalMinorStreetStage.running(s);
    }
    private static boolean readyOriginalWall(ServerLevel l){
        var claims=TerritoryHundredRuntime.claims(l.getServer());var route=TerritoryHundredRuntime.roadNetwork(l.getServer());
        var ward=CapitalWard.active(l);if(ward==null||claims.isEmpty()||route.isEmpty())return false;
        var b=VillageCapitalWalls.plan(claims.getFirst(),claims,route.get(),ward,l.getSeed());
        if(b.gates().isEmpty())return false;
        for(var gate:b.gates()){
            var p=new BlockPos(gate.x(),ward.core()+12,gate.z());
            if(!l.hasChunkAt(p)||l.getBlockState(p).isAir())return false;
        }
        return true;
    }
    static final class Data extends SavedData{
        static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
        int mask;
        Data(){}
        boolean has(Stage s){return (mask&(1<<s.ordinal()))!=0;}
        void advance(Stage stage){int next=mask|1<<stage.ordinal();if(next!=mask){mask=next;setDirty();}}
        Optional<Stage> next(){return Arrays.stream(Stage.values()).filter(s->!has(s)).findFirst();}
        static Data load(CompoundTag t,HolderLookup.Provider p){var d=new Data();d.mask=t.getInt("FinishedStages");return d;}
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){t.putInt("FinishedStages",mask);return t;}
    }
}
