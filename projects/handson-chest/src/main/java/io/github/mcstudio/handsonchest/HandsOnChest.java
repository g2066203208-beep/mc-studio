package io.github.mcstudio.handsonchest;

import net.neoforged.fml.common.Mod;

@Mod(HandsOnChest.ID)
public final class HandsOnChest {
    public static final String ID = "handson_chest";
    public HandsOnChest() { ChestStation.register(); NativeStations.register(); }
}
