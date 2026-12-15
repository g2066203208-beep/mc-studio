package dev.aeroprobe;

import java.nio.file.*;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Creates one genuine singleplayer world through Minecraft's normal world-creation screen. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class FreshWorldBootstrap {
    private static final boolean ARMED=Boolean.getBoolean("godone.create.fresh");
    private static int state;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!ARMED||state>=3)return;
        var mc=Minecraft.getInstance();
        if(mc.getOverlay()!=null)return;
        try{
            if(state==0&&mc.screen instanceof TitleScreen){
                var saves=mc.gameDirectory.toPath().resolve("saves");
                if(Files.exists(saves))try(var roots=Files.list(saves)){
                    if(roots.findAny().isPresent())throw new IllegalStateException("A save already exists; refusing creation");
                }
                var mods=ModList.get();
                for(var required:new String[]{"reterraforged","aeronautics_bundled","create","sable","voxy","diorama"})
                    if(!mods.isLoaded(required))throw new IllegalStateException("Required mod not loaded: "+required);
                if(mods.getMods().stream().noneMatch(m->m.getModId().toLowerCase(Locale.ROOT).contains("pivotal")
                    ||m.getDisplayName().toLowerCase(Locale.ROOT).contains("pivotal")))
                    throw new IllegalStateException("Create:Pivotal not loaded");
                state=1;
                System.out.println("GODONE_FRESH_WORLD_REQUIRED_MODS_OK reterraforged aeronautics create pivotal sable voxy diorama");
                CreateWorldScreen.openFresh(mc,mc.screen);
                return;
            }
            if(state==1&&mc.screen instanceof CreateWorldScreen create){
                create.getUiState().setName("AeronauticsDev");
                var build=create.children().stream().filter(w->w instanceof Button).map(w->(Button)w)
                    .filter(w->w.visible&&w.active&&w.getMessage().getContents() instanceof TranslatableContents k
                        &&k.getKey().equals("selectWorld.create")).findFirst();
                if(build.isEmpty())return;
                state=2;
                System.out.println("GODONE_FRESH_WORLD_NATIVE_CREATE folder="+create.getUiState().getTargetFolder());
                build.orElseThrow().onPress();
                return;
            }
            if(state==2&&mc.screen instanceof ConfirmScreen confirm
                &&confirm.getTitle().getContents() instanceof TranslatableContents k
                &&k.getKey().equals("selectWorld.warning.experimental.title")){
                var proceed=confirm.children().stream().filter(w->w instanceof Button).map(w->(Button)w)
                    .filter(w->w.active&&w.visible&&w.getMessage().getContents() instanceof TranslatableContents b
                        &&b.getKey().equals("gui.yes")).findFirst();
                if(proceed.isEmpty())return;
                state=3;
                proceed.orElseThrow().onPress();
            }
        }catch(Exception ex){state=3;System.err.println("GODONE_FRESH_WORLD_ABORT "+ex);}
    }
}
