package dev.realwalkers.mixin;

import dev.realwalkers.AbyssVeilClient;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class AbyssSoundMix {
 @Shadow @Final private Map<SoundInstance,ChannelAccess.ChannelHandle> instanceToChannel;
 @Shadow protected abstract float calculateVolume(SoundInstance sound);
 @Unique private boolean godone$wasMixing;
 @Inject(method="tick",at=@At("TAIL"))
 private void godone$localVeilMix(boolean paused,CallbackInfo ci){
  boolean active=AbyssVeilClient.mixActive();
  if(active||godone$wasMixing)instanceToChannel.forEach((sound,handle)->{
   float volume=calculateVolume(sound)*AbyssVeilClient.gain(sound);
   handle.execute(channel->channel.setVolume(volume));
  });
  godone$wasMixing=active;
 }
}
