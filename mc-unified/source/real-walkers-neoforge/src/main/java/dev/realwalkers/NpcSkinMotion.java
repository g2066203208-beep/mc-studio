package dev.realwalkers;

import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Optional, local-resource eye frames. Both native render paths share the same frame clock. */
@EventBusSubscriber(modid = "realwalkers", value = Dist.CLIENT)
final class NpcSkinMotion {
    private static final boolean WITNESS = Boolean.getBoolean("godone.skinMotionWitness");
    private static final Map<String,ResourceLocation> WITNESS_FIRST = new HashMap<>();
    private static final java.util.Set<String> WITNESS_SHOWN = new HashSet<>();
    private static final int MAX_NEARBY = 4, MAX_FRAMES = 12;
    private static final String PATH = "textures/entity/npc_pool/";
    private static final ResourceLocation[] NONE = new ResourceLocation[0];
    private static final Map<String, Clip> CATALOG = new HashMap<>();
    private static final Map<String, Clip> WARM = new HashMap<>();
    private static final Clip ABSENT = new Clip(NONE, new int[0], 0);
    private static List<String> wanted = List.of();
    private static int tick;

    private NpcSkinMotion() {}

    static ResourceLocation sampled(Walker npc, String digest, ResourceLocation base) {
        Clip clip = WARM.get(digest);
        if (clip == null || clip.ready != clip.textures.length || clip.cycle == 0 || !wanted.contains(digest)) return base;
        long clock = npc.level().getGameTime() + npc.getUUID().getLeastSignificantBits() % 600;
        int phase = Math.floorMod(clock, clip.cycle);
        for (int i = 0; i < clip.textures.length; i++) {
            if (phase < clip.ticks[i]) {
                var frame=clip.textures[i];
                if(WITNESS && WITNESS_FIRST.size()<48 && !WITNESS_SHOWN.contains(digest)){
                    var old=WITNESS_FIRST.putIfAbsent(digest,frame);
                    if(old!=null && !old.equals(frame) && WITNESS_SHOWN.add(digest))
                        com.mojang.logging.LogUtils.getLogger().info("GODONE_NPC_SKIN_NATIVE_EYE_FRAME npc={} digest={} {} -> {}",npc.getUUID(),digest,old,frame);
                }
                return frame;
            }
            phase -= clip.ticks[i];
        }
        return base;
    }

    @SubscribeEvent static void clientTick(ClientTickEvent.Post ignored) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            for (Clip clip : WARM.values()) release(mc, clip);
            WARM.clear();
            wanted = List.of();
            return;
        }
        if (++tick % 8 == 0) {
            var area = mc.player.getBoundingBox().inflate(18);
            var nearby = mc.level.getEntitiesOfClass(Walker.class, area,
                    npc -> !npc.isZombieAppearance() && npc.assignedSkinKey().length() == 69);
            wanted = nearby.stream().sorted(Comparator.comparingDouble(npc -> npc.distanceToSqr(mc.player)))
                .map(npc -> npc.assignedSkinKey().substring(0,64)).distinct().limit(MAX_NEARBY).toList();
            var keep = new HashSet<>(wanted);
            WARM.entrySet().removeIf(entry -> {
                if (keep.contains(entry.getKey())) return false;
                release(mc, entry.getValue());
                return true;
            });
        }
        // At most one GPU upload in a client tick, not in getSkin() or inside an entity draw call.
        for (String id : wanted) {
            Clip clip = WARM.get(id);
            if (clip == null) {
                Clip template = CATALOG.computeIfAbsent(id, key -> read(mc, key));
                if (template == ABSENT) continue;
                clip = new Clip(template.textures, template.ticks, template.cycle);
                WARM.put(id, clip);
            }
            if (clip.ready >= clip.textures.length) continue;
            mc.getTextureManager().getTexture(clip.textures[clip.ready++]);
            break;
        }
    }

    private static Clip read(Minecraft mc, String digest) {
        var metadata = id("npc_pool/" + digest + ".json");
        var resources = mc.getResourceManager();
        var selected = resources.getResource(metadata);
        if (selected.isEmpty()) return ABSENT;
        try (Reader reader = selected.get().openAsReader()) {
            var doc = JsonParser.parseReader(reader).getAsJsonObject();
            var frames = doc.getAsJsonArray("frames");
            if (frames == null || frames.isEmpty() || frames.size() > MAX_FRAMES) return ABSENT;
            var textures = new ResourceLocation[frames.size()];
            var lengths = new int[frames.size()];
            int total = 0;
            for (int i = 0; i < frames.size(); i++) {
                var frame = frames.get(i).getAsJsonPrimitive();
                if (!frame.isNumber() || !frame.getAsString().matches("[1-9][0-9]{0,2}")) return ABSENT;
                int count = frame.getAsInt();
                if (count > 240 || (total += count) > 600) return ABSENT;
                textures[i] = id(PATH + digest + "/" + i + ".png");
                if (resources.getResource(textures[i]).isEmpty()) return ABSENT;
                lengths[i] = count;
            }
            return new Clip(textures, lengths, total);
        } catch (Exception ex) {
            return ABSENT; // missing or malformed optional effect must never replace the original skin
        }
    }

    private static void release(Minecraft mc, Clip clip) {
        for (int i = 0; i < clip.ready; i++) mc.getTextureManager().release(clip.textures[i]);
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("realwalkers", path); }

    private static final class Clip {
        final ResourceLocation[] textures;
        final int[] ticks;
        final int cycle;
        int ready;
        Clip(ResourceLocation[] textures, int[] ticks, int cycle) {
            this.textures = textures; this.ticks = ticks; this.cycle = cycle;
        }
    }

    @EventBusSubscriber(modid = "realwalkers", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Reload {
        @SubscribeEvent static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                var mc = Minecraft.getInstance();
                for (Clip clip : WARM.values()) release(mc, clip);
                CATALOG.clear();
                WARM.clear();
                wanted = List.of();
            });
        }
    }
}
