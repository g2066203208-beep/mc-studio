package io.github.mcstudio.handsonchest.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Local presentation state only. Inventory operations still use Diegesis' original targets. */
public final class ChestInventory {
    private static boolean expanded;
    private static boolean tabDown;
    private ChestInventory() {}
    public static boolean expanded() { return expanded; }
    public static void reset() { expanded = false; tabDown = false; }
    public static boolean key(int key) {
        if (key != GLFW.GLFW_KEY_TAB) return false;
        if (!tabDown) expanded = !expanded;
        tabDown = true;
        return true;
    }
    public static void frame() {
        if (GLFW.glfwGetKey(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_TAB) == GLFW.GLFW_RELEASE)
            tabDown = false;
    }
}
