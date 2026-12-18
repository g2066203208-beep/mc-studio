package dev.realwalkers.mixin;

import java.io.IOException;
import java.util.Optional;
import dev.realwalkers.GodoneOrigin;
import dev.realwalkers.GodoneOriginScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import dev.realwalkers.worldgen.CityFirstGenerator;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreateWorldScreen.class)
abstract class GodoneWorldOriginMixin implements dev.realwalkers.GodoneOriginEntry {
    @Shadow public abstract WorldCreationUiState getUiState();
    @Shadow private boolean recreated;
    @Shadow private void onCreate(){throw new AssertionError();}
    @Unique private GodoneOrigin.Choice godone$origin;
    @Inject(method="onCreate",at=@At("HEAD"),cancellable=true,require=1)
    private void godone$choose(CallbackInfo ci){
        var create=(CreateWorldScreen)(Object)this;
        if(godone$origin==null){
            ci.cancel();
            Minecraft.getInstance().setScreen(new GodoneOriginScreen(create,choice->{
                godone$origin=choice;
                Minecraft.getInstance().setScreen(create);
                onCreate();
            }));
            return;
        }
        if(godone$origin.hardcore()){
            getUiState().setGameMode(WorldCreationUiState.SelectedGameMode.HARDCORE);
            getUiState().setAllowCommands(false);
            if(!getUiState().isHardcore()){
                ci.cancel();godone$origin=null;
                Minecraft.getInstance().setScreen(new GodoneOriginScreen(create,choice->{godone$origin=choice;Minecraft.getInstance().setScreen(create);onCreate();},
                    "调试世界不能使用无神极限开局。返回后换一个世界类型。"));
            }
        }
        if(!ci.isCancelled()&&!recreated){
            var state=getUiState();
            var selected=state.getWorldType().preset();
            // Keep the vanilla "Normal" UI and exact noise/biome definition. Add Godone surface
            // structures only when this is a fresh default world, before dimensions are baked.
            if(selected!=null&&selected.is(WorldPresets.NORMAL)&&
               state.getSettings().selectedDimensions().overworld().getClass()==NoiseBasedChunkGenerator.class){
                state.updateDimensions((registries,world)->{
                    var terrain=(NoiseBasedChunkGenerator)world.overworld();
                    return world.replaceOverworldGenerator(registries,
                        new CityFirstGenerator(terrain.getBiomeSource(),terrain.generatorSettings()));
                });
            }
        }
    }
    @Inject(method="createNewWorldDirectory",at=@At("RETURN"),cancellable=true,require=1)
    private void godone$write(CallbackInfoReturnable<Optional<LevelStorageSource.LevelStorageAccess>> cir){
        var access=cir.getReturnValue();if(access.isEmpty())return;
        try{
            if(godone$origin==null)throw new IOException("Missing world origin");
            GodoneOrigin.writeNew(access.get().getLevelPath(LevelResource.ROOT),godone$origin);
        }catch(IOException failure){
            org.slf4j.LoggerFactory.getLogger(getClass()).error("Godone could not record the world origin",failure);
            try{access.get().close();}catch(IOException e){failure.addSuppressed(e);}
            cir.setReturnValue(Optional.empty());
            var create=(CreateWorldScreen)(Object)this;godone$origin=null;
            Minecraft.getInstance().setScreen(new GodoneOriginScreen(create,choice->{godone$origin=choice;Minecraft.getInstance().setScreen(create);onCreate();},
                "世界开局无法保存。未启动世界，请返回检查保存目录。"));
        }
    }
}
