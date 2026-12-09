package dev.reme.livingskin;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
@EventBusSubscriber(modid="reme_livingskin",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class EditorKey {
    private static final KeyMapping OPEN=new KeyMapping("key.reme_livingskin.editor",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_F8,"key.categories.reme_livingskin");
    @SubscribeEvent public static void register(RegisterKeyMappingsEvent e){e.register(OPEN);}
    @EventBusSubscriber(modid="reme_livingskin",value=Dist.CLIENT)
    public static final class Tick {
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){Minecraft mc=Minecraft.getInstance();while(OPEN.consumeClick()){if(mc.screen instanceof SkinEditor)mc.setScreen(null);else if(mc.level!=null&&mc.screen==null)mc.setScreen(new SkinEditor());}}
    }
}
