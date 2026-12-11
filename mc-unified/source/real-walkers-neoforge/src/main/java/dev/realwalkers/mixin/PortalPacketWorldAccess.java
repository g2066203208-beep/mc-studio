package dev.realwalkers.mixin;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ClientPacketListener.class)
public interface PortalPacketWorldAccess {
    @Accessor("level") void realwalkers$setTrackedWorld(ClientLevel level);
    @Accessor("levelData") void realwalkers$setTrackedWorldData(ClientLevel.ClientLevelData levelData);
}
