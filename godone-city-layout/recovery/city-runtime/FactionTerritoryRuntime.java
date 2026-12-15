package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Overworld server-owned API. No public unchecked bypass, no terrain/world block writes. */
@EventBusSubscriber(modid="aeroprobe")
public final class FactionTerritoryRuntime {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private record Data(int version,long seed,String dimension,List<FactionTerritoryLedger.Entry> factions){}
    private record World(MinecraftServer server,Path path,FactionTerritoryLedger ledger,boolean mayImportHistorical){}
    private static volatile World state;
    private FactionTerritoryRuntime(){}
    static List<FactionTerritoryLedger.RenderClaim> snapshot(MinecraftServer server){
        var v=state;return v!=null&&v.server()==server?v.ledger().boundaries():List.of();
    }
    static boolean authoritative(MinecraftServer server){
        var v=state;return v!=null&&v.server()==server&&!v.mayImportHistorical();
    }
    public static String ownerAt(MinecraftServer server,int blockX,int blockZ){
        var v=state;
        return v==null||v.server()!=server?null:v.ledger().owner(Math.floorDiv(blockX,16),Math.floorDiv(blockZ,16));
    }
    private static World require(CommandSourceStack requester){
        if(requester==null||!requester.hasPermission(2)||requester.getLevel().dimension()!=Level.OVERWORLD||!requester.getServer().isSameThread())
            throw new SecurityException("Territory writes require a level-2 server authority on the overworld server thread");
        var v=state;
        if(v==null||v.server()!=requester.getServer())throw new IllegalStateException("Territory store unavailable for this world");
        return v;
    }
    public static void register(CommandSourceStack requester,String faction,FactionTerritoryLedger.Style style)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().register(faction,style));
    }
    public static void claim(CommandSourceStack requester,String faction,int chunkX,int chunkZ)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().mutate(faction,new CityPlanner.Point(chunkX,chunkZ),true));
    }
    public static void revoke(CommandSourceStack requester,String faction,int chunkX,int chunkZ)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().mutate(faction,new CityPlanner.Point(chunkX,chunkZ),false));
    }
    public static void replace(CommandSourceStack requester,String faction,Collection<CityPlanner.Point> currentClaims)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().replace(faction,currentClaims));
    }
    public static void setStyle(CommandSourceStack requester,String faction,FactionTerritoryLedger.Style style)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().style(faction,style));
    }
    public static void unregisterEmpty(CommandSourceStack requester,String faction)throws java.io.IOException{
        var v=require(requester);commit(v,v.ledger().unregisterEmpty(faction));
    }
    public static int changeRegion(CommandSourceStack requester,String faction,Collection<CityPlanner.Point> region,
                                   boolean claim,FactionTerritoryLedger.Style requestedStyle)throws java.io.IOException{
        var v=require(requester);
        var ledger=v.ledger();var existing=ledger.entry(faction);
        if(existing==null) {
            if(!claim||requestedStyle==null)throw new IllegalArgumentException("Faction not registered");
            ledger=ledger.register(faction,requestedStyle);existing=ledger.entry(faction);
        } else if(claim&&requestedStyle!=null&&!existing.style().item().equals(requestedStyle.item()))
            throw new IllegalArgumentException("Different emblem: use /godoneclaim style explicitly");
        var next=new HashSet<>(existing.chunks());int count=next.size();
        if(claim)next.addAll(region);else next.removeAll(region);
        int delta=Math.abs(next.size()-count);
        if(delta!=0)commit(v,ledger.replace(faction,next));
        return delta;
    }
    private static void commit(World v,FactionTerritoryLedger next)throws java.io.IOException{
        if(v.ledger()==next)return; // no-op mutation
        var json=GSON.toJson(new Data(1,v.server().overworld().getSeed(),"minecraft:overworld",next.entries()));
        if(Files.isSymbolicLink(v.path())||json.length()>8_000_000)throw new java.io.IOException("Unsafe faction territory data destination");
        Files.createDirectories(v.path().getParent());
        var tmp=Files.createTempFile(v.path().getParent(),".godone-territory-",".tmp");
        try{
            Files.writeString(tmp,json,StandardCharsets.UTF_8,StandardOpenOption.TRUNCATE_EXISTING);
            Files.move(tmp,v.path(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
        state=new World(v.server(),v.path(),next,false);
        LogUtils.getLogger().info("GODONE_FACTION_TERRITORY_UPDATED factions={} visible_boundaries={}",next.entries().size(),next.boundaries().size());
    }
    @SubscribeEvent public static void start(ServerStartedEvent e){
        var s=e.getServer();
        var p=s.getWorldPath(LevelResource.ROOT).resolve("data/godone-faction-territories-v1.json");
        state=null;
        try{
            if(!Files.exists(p,LinkOption.NOFOLLOW_LINKS)){
                state=new World(s,p,FactionTerritoryLedger.empty(),true);return;
            }
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>8_000_000)throw new java.io.IOException("Unsafe territory file");
            var data=GSON.fromJson(Files.readString(p),Data.class);
            if(data.version()!=1||data.seed()!=s.overworld().getSeed()||!data.dimension().equals("minecraft:overworld"))
                throw new java.io.IOException("Territory file seed/dimension/schema mismatch");
            state=new World(s,p,new FactionTerritoryLedger(data.factions()),false);
        }catch(Exception ex){LogUtils.getLogger().warn("GODONE_FACTION_TERRITORY_BLOCKED; original file unchanged",ex);}
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var v=state;var original=FlatTerritoryState.get();
        if(v==null||v.server()!=e.getServer()||!v.mayImportHistorical()||original.server()!=e.getServer())return;
        var imports=new ArrayList<FactionTerritoryLedger.Entry>();
        for(var claim:original.claims()){
            var style=switch(original.styles().getOrDefault(claim.owner(),"")){
                case "emerald" -> new FactionTerritoryLedger.Style("minecraft:emerald","SOUTH",0x15704d);
                case "cogwheel" -> new FactionTerritoryLedger.Style("create:cogwheel","UP",0xa57031);
                default -> null;
            };
            if(style!=null)imports.add(new FactionTerritoryLedger.Entry(claim.owner(),style,claim.chunks()));
        }
        try{commit(v,new FactionTerritoryLedger(imports));}
        catch(Exception ex){
            state=new World(v.server(),v.path(),v.ledger(),false);
            LogUtils.getLogger().warn("GODONE_FACTION_TERRITORY_IMPORT_BLOCKED",ex);
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        if(state!=null&&state.server()==e.getServer())state=null;
    }
}
