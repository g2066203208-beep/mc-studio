package dev.realwalkers;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;

/** Uses the genuine vanilla book reader with immutable, literal server-provided pages. */
final class DivineStatuteBookReader {
    static void show(List<String> pages){
        var view=new BookViewScreen.BookAccess(pages.stream().<Component>map(Component::literal).toList());
        Minecraft.getInstance().setScreen(new BookViewScreen(view){@Override public boolean isPauseScreen(){return false;}});
    }
}
