package rcmotion.setup;

import com.xtracr.realcamera.RealCameraCore;
import com.xtracr.realcamera.config.BindTarget;
import com.xtracr.realcamera.config.ConfigFile;
import com.xtracr.realcamera.config.ModConfig;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(
   modid = "rc_motion_minimal",
   value = {Dist.CLIENT}
)
public final class FirstRun {
   private static final Logger LOG = LoggerFactory.getLogger("Native Motion Setup");
   private static final List<ResourceLocation> PLAYER_FILES = List.of(
      ResourceLocation.withDefaultNamespace("emf/cem/player.jem"),
      ResourceLocation.withDefaultNamespace("emf/cem/player_slim.jem"),
      ResourceLocation.withDefaultNamespace("optifine/cem/player.jem"),
      ResourceLocation.withDefaultNamespace("optifine/cem/player_slim.jem")
   );
   private static boolean started;
   private static boolean needsPlayerPack;
   private static boolean notified;

   @SubscribeEvent
   public static void onTick(Post var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (var1 != null && var1.isGameLoadFinished() && var1.getOverlay() == null) {
         if (!started) {
            started = true;
            if (!Boolean.parseBoolean(System.getProperty("rcmotion.setup.enabled", "true"))) {
               return;
            }

            try {
               applyCamera();
               choosePlayerPack(var1);
            } catch (IOException | LinkageError | RuntimeException var3) {
               LOG.warn("First-run setup could not finish; original mods are unchanged", var3);
            }
         }

         if (needsPlayerPack && !notified && var1.player != null) {
            notified = true;
            var1.player.displayClientMessage(Component.translatable("rcmotion.setup.playerpack"), false);
         }
      }
   }

   private static void applyCamera() throws IOException {
      Path var0 = FMLPaths.CONFIGDIR.get();
      if (!Files.exists(var0.resolve("rcmotion-camera-setup-v1.done"))) {
         ModConfig var1 = ConfigFile.config();
         Path var2 = var0.resolve("realcamera.json");
         Path var3 = var0.resolve("realcamera.before-native-motion-setup.json");
         if (Files.isRegularFile(var2) && Files.notExists(var3)) {
            Files.copy(var2, var3);
         }

         for (BindTarget var5 : BindTarget.DEFAULT_TARGETS) {
            String var6 = var5.name();
            if ((var6.equals("minecraft_head_2") || var6.equals("skin_head_2"))
               && var1.binding.targetList.stream().noneMatch(var1x -> var1x.name().equals(var6))) {
               var1.putBindTarget(var5);
            }
         }

         var1.enabled = true;
         var1.renderModel = true;
         var1.isClassic = false;
         var1.binding.activeConfigIndex = 2;
         var1.clamp();
         ConfigFile.save();
         RealCameraCore.reset();
         Files.writeString(var0.resolve("rcmotion-camera-setup-v1.done"), "enabled, renderModel, full head\n", StandardOpenOption.CREATE_NEW);
         LOG.info(
            "First-run camera setup complete: enabled={} renderModel={} activeConfigIndex={}",
            new Object[]{var1.enabled, var1.renderModel, var1.binding.activeConfigIndex}
         );
      }
   }

   private static boolean playerModelPresent(ResourceManager var0) {
      return PLAYER_FILES.stream().anyMatch(var1 -> var0.getResource(var1).isPresent());
   }

   private static int playerPackRank(Pack var0) {
      String var1 = (var0.getId() + " " + var0.getTitle().getString()).toLowerCase(Locale.ROOT);
      if (!var0.getId().startsWith("file/") || !var0.getCompatibility().isCompatible()) {
         return -1;
      } else if (var1.contains("fa+player-v1.1") || var1.contains("player add-on 1.1")) {
         return 0;
      } else if (var1.contains("fa+player") || var1.contains("player extension")) {
         return 1;
      } else {
         return var1.contains("fresh moves") ? 2 : -1;
      }
   }

   private static boolean hasPlayerFiles(Pack var0) {
      try {
         PackResources var1 = var0.open();

         boolean var2;
         try {
            var2 = PLAYER_FILES.stream().anyMatch(var1x -> var1.getResource(PackType.CLIENT_RESOURCES, var1x) != null);
         } catch (Throwable var5) {
            if (var1 != null) {
               try {
                  var1.close();
               } catch (Throwable var4) {
                  var5.addSuppressed(var4);
               }
            }

            throw var5;
         }

         if (var1 != null) {
            var1.close();
         }

         return var2;
      } catch (RuntimeException var6) {
         return false;
      }
   }

   private static void choosePlayerPack(Minecraft var0) throws IOException {
      Path var1 = FMLPaths.CONFIGDIR.get().resolve("rcmotion-playerpack-setup-v1.done");
      if (!Files.exists(var1)) {
         if (playerModelPresent(var0.getResourceManager())) {
            markPack(var1, "existing EMF player resources preserved");
         } else {
            PackRepository var2 = var0.getResourcePackRepository();
            Optional var3 = var2.getAvailablePacks()
               .stream()
               .filter(var0x -> playerPackRank(var0x) >= 0)
               .filter(FirstRun::hasPlayerFiles)
               .min(Comparator.comparingInt(FirstRun::playerPackRank).thenComparing(Pack::getId));
            if (var3.isEmpty()) {
               needsPlayerPack = true;
               LOG.warn("No supported animated player pack installed. Real Camera enabled; Touch 'n Motion player poses need an EMF player pack.");
            } else {
               List var4 = List.copyOf(var2.getSelectedIds());
               LinkedHashSet var5 = new LinkedHashSet(var4);
               String var6 = ((Pack)var3.get()).getId();
               var5.add(var6);
               var2.setSelected(var5);
               var0.options.updateResourcePacks(var2);
               var0.reloadResourcePacks().whenComplete((var5x, var6x) -> var0.execute(() -> {
                     if (var6x == null && playerModelPresent(var0.getResourceManager())) {
                        markPack(var1, var6);
                        LOG.info("First-run player pack enabled: {}", var6);
                     } else {
                        LOG.warn("Player pack did not finish loading: {}", var6, var6x);
                        var2.setSelected(var4);
                        var0.options.updateResourcePacks(var2);
                        needsPlayerPack = true;
                     }
                  }));
            }
         }
      }
   }

   private static void markPack(Path var0, String var1) {
      try {
         Files.writeString(var0, var1 + "\n", StandardOpenOption.CREATE_NEW);
      } catch (FileAlreadyExistsException var3) {
      } catch (IOException var4) {
         LOG.warn("Could not save first-run marker", var4);
      }
   }

   private FirstRun() {
   }
}
