package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.HashSet;
import java.util.List;

/** Visual-only sidecar to the founding city's state. Never writes or loads any chunks. */
final class MechanicalBoundaryState {
    private MechanicalBoundaryState() {}
    record Binding(MinecraftServer server, List<CityChunkBoundary.Segment> edges) {}
    private static volatile Binding binding = new Binding(null, List.of());

    static Binding get() { return binding; }

    static void start(ServerStartedEvent event) {
        var server = event.getServer();
        binding = new Binding(server, List.of());
        var file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(
            "godone-mechanical-cohesive-territory-v1.json");
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return;
            if (Files.size(file) > 8_000_000) throw new IllegalArgumentException("Oversize territory");
            var edges = decode(Files.readString(file), server.overworld().getSeed());
            binding = new Binding(server, edges);
            LogUtils.getLogger().info("GODONE_MECHANICAL_SHIELD_BOUND edges={} visual_only=true", edges.size());
        } catch (Exception ex) {
            LogUtils.getLogger().warn("Godone mechanical shield not bound to this world", ex);
        }
    }

    static void stop(ServerStoppingEvent event) {
        if (event.getServer() == binding.server()) binding = new Binding(null, List.of());
    }

    static List<CityChunkBoundary.Segment> decode(String document, long seed) {
        var root = JsonParser.parseString(document).getAsJsonObject();
        if (!"LAYOUT_ONLY".equals(root.get("phase").getAsString()))
            throw new IllegalArgumentException("Unexpected mechanical territory phase");
        var plan = new Gson().fromJson(root.get("plan"), CityPlanner.Plan.class);
        if (plan.seed()!=seed || !plan.deferred().isEmpty() || plan.cities().size()!=1)
            throw new IllegalArgumentException("Mechanical territory is incomplete or belongs to another seed");
        var city=plan.cities().getFirst();
        if (!"mechanical_industry".equals(city.id()) || city.cells().isEmpty() || city.cells().size()>4096 ||
            city.enclosure().isEmpty() || city.enclosure().size()>16384)
            throw new IllegalArgumentException("Unexpected mechanical territory");
        var occupied=new HashSet<CityPlanner.Point>();
        for (var cell:city.cells()) {
            var p=cell.point();
            if (Math.abs((long)p.x())>1_875_000L || Math.abs((long)p.z())>1_875_000L || !occupied.add(p))
                throw new IllegalArgumentException("Bad or duplicate mechanical cell");
        }
        var expected = new HashSet<CityPlanner.Edge>();
        for (var p:occupied) for (var side:CityPlanner.Side.values()) {
            int x=p.x(), z=p.z();
            switch(side) { case NORTH -> z--; case SOUTH -> z++; case EAST -> x++; case WEST -> x--; }
            if (!occupied.contains(new CityPlanner.Point(x,z))) expected.add(new CityPlanner.Edge(p,side,false));
        }
        for (var e:city.enclosure())
            if (!expected.remove(new CityPlanner.Edge(e.point(),e.side(),false)))
                throw new IllegalArgumentException("Bad or duplicate mechanical edge");
        if (!expected.isEmpty()) throw new IllegalArgumentException("Incomplete mechanical perimeter");
        return CityChunkBoundary.from(plan);
    }
}
