package dev.realwalkers.city;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Existing flat-save claims only. They neither add blocks nor enforce movement/monster rules. */
@EventBusSubscriber(modid="aeroprobe")
public final class FlatTerritoryState {
    public static final String FLAG="godone.flatTerritories";
    record Binding(MinecraftServer server,List<TerritoryClaimGrid.Claim> claims,Map<String,String> styles){}
    private static volatile Binding value = new Binding(null,List.of(),Map.of());
    static Binding get(){return value;}
    public static String ownerAt(MinecraftServer server,int x,int z){
        var v=value;return v.server()==server?TerritoryClaimGrid.ownerAt(v.claims(),x,z):null;
    }
    @SubscribeEvent public static void start(ServerStartedEvent e){
        var s=e.getServer();
        if(!CityStartupAdapter.isCanonicalWorld(s)||
            !(s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource))return;
        try{
            var dir=s.getWorldPath(LevelResource.ROOT).resolve("data");
            var checkpoint=dir.resolve("godone-flat-territories-v1.json");
            if(!Files.exists(checkpoint,LinkOption.NOFOLLOW_LINKS)&&!Boolean.getBoolean(FLAG))return;
            var lines=Files.readAllLines(dir.resolve("godone-flat-villages-v1.tsv"));
            if(lines.size()!=3||!Files.isRegularFile(dir.resolve("godone-flat-trade-road-v1.tsv"),LinkOption.NOFOLLOW_LINKS))
                throw new IllegalStateException("Two villages and their confirmed road are required");
            var sites=new ArrayList<TerritoryClaimGrid.Site>();
            for(int i=1;i<3;i++){
                var row=lines.get(i).split("\t",-1);
                if(row.length!=7||!row[0].equals(i==1?"qicheng":"mechanical")||Integer.parseInt(row[6])<1000)
                    throw new IllegalStateException("Unrecognized village marker");
                sites.add(new TerritoryClaimGrid.Site(row[0],Integer.parseInt(row[1]),Integer.parseInt(row[2]),25));
            }
            var claims=TerritoryClaimGrid.fromWalls(sites);
            if(claims.stream().anyMatch(c->c.chunks().size()!=16||c.edges().size()!=16)||TerritoryClaimGrid.ownerAt(claims,0,0)!=null)
                throw new IllegalStateException("Unexpected village geometry");
            var styles=Map.of("qicheng","emerald","mechanical","cogwheel");
            var doc=new LinkedHashMap<String,Object>();
            doc.put("schema",1);doc.put("seed",s.overworld().getSeed());doc.put("dimension","minecraft:overworld");
            doc.put("blockPolicy","VISUAL_ONLY");doc.put("styles",styles);doc.put("sources",List.copyOf(sites));doc.put("claims",claims);
            var json=new GsonBuilder().setPrettyPrinting().create().toJson(doc);
            if(Files.exists(checkpoint,LinkOption.NOFOLLOW_LINKS)){
                if(!Files.isRegularFile(checkpoint,LinkOption.NOFOLLOW_LINKS)||Files.size(checkpoint)>100000||
                    !JsonParser.parseString(Files.readString(checkpoint)).equals(JsonParser.parseString(json)))
                    throw new IllegalStateException("Existing territory checkpoint differs; did not overwrite");
            }else if(!CityStartupAdapter.publish(checkpoint,json))throw new IllegalStateException("Checkpoint publication not confirmed");
            value=new Binding(s,claims,styles);
            LogUtils.getLogger().info("GODONE_FLAT_TERRITORIES_BOUND villages=2 chunks=32 perimeter_segments=32 middle_owner=false visual_only=true");
        }catch(Exception ex){LogUtils.getLogger().warn("GODONE_FLAT_TERRITORIES_REFUSED",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        if(value.server()==e.getServer())value=new Binding(null,List.of(),Map.of());
    }
}
