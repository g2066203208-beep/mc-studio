package dev.reme.workshop;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** CI-only construction driver injected into the isolated aeroprobe source set. */
@EventBusSubscriber(modid = "aeroprobe")
public final class WorkshopDriver {
    private static List<List<String>> phases;
    private static int phase, delay = 100;
    private static String pending;
    private static boolean done;
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        String dir = System.getenv("WORKSHOP_EVIDENCE");
        if (dir == null || done) return;
        MinecraftServer server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        if (!server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("AeroGarageWorkshop")) return;
        Path out = Path.of(dir);
        try {
            if (phases == null) {
                phases = new ArrayList<>();
                for (String line : Files.readAllLines(out.resolve("plan.txt"))) {
                    if (line.startsWith("FRAME ")) phases.add(new ArrayList<>());
                    phases.get(phases.size()-1).add(line);
                }
                System.out.println("WORKSHOP_JOINED_WORLD");
            }
            if (pending != null) {
                if (!Files.exists(out.resolve("ack-"+pending))) return;
                pending = null;
                delay = 60;
                if (phase == phases.size()) {
                    Files.writeString(out.resolve("complete.txt"), "All live block checks and native structure export completed.\n");
                    System.out.println("WORKSHOP_COMPLETE");
                    done = true;
                }
                return;
            }
            if (delay-- > 0) return;
            ServerLevel level = server.overworld();
            List<String> stage = phases.get(phase++);
            String frame = stage.get(0).substring(6);
            int checked=0;
            for (String line : stage.subList(1,stage.size())) {
                if (line.startsWith("CMD ")) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPermission(4), line.substring(4));
                } else if (line.startsWith("CHECK ")) {
                    String[] t = line.split(" ");
                    BlockPos p = new BlockPos(Integer.parseInt(t[1]),Integer.parseInt(t[2]),Integer.parseInt(t[3]));
                    String id=BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString();
                    if (!id.equals(t[4])) throw new IllegalStateException("Block mismatch at "+p+": expected "+t[4]+", got "+id);
                    checked++;
                } else if (line.startsWith("STATE ")) {
                    String[] t = line.split(" ");
                    BlockPos p = new BlockPos(Integer.parseInt(t[1]),Integer.parseInt(t[2]),Integer.parseInt(t[3]));
                    String[] kv = t[4].split("=");
                    var state = level.getBlockState(p);
                    boolean matches = state.getValues().entrySet().stream().anyMatch(e -> e.getKey().getName().equals(kv[0]) && e.getValue().toString().equals(kv[1]));
                    if (!matches) throw new IllegalStateException("State mismatch at "+p+": "+t[4]+" actual "+state);
                    checked++;
                } else if (line.equals("EXPORT")) {
                    StructureTemplate template = new StructureTemplate();
                    template.fillFromWorld(level,new BlockPos(50,69,-2),new Vec3i(24,17,22),false,Blocks.STRUCTURE_VOID);
                    NbtIo.writeCompressed(template.save(new CompoundTag()),out.resolve("rowhouse-v01.nbt"));
                    System.out.println("WORKSHOP_NATIVE_EXPORT");
                }
            }
            System.out.println("WORKSHOP_CHECKED "+frame+" "+checked);
            pending=frame;
            System.out.println("WORKSHOP_FRAME "+frame);
        } catch (Throwable e) {
            done=true;
            e.printStackTrace();
            try { Files.writeString(out.resolve("failure.txt"),e.toString()); } catch (Exception ignored) {}
            System.out.println("WORKSHOP_FAILED "+e);
        }
    }
}
