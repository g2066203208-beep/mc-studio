package dev.reme.workshop;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Native registry export in the isolated exact pack; no world or asset redistribution. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class NativeBlockRegistryExport {
    private static boolean written;
    private static <T extends Comparable<T>> void writeProperty(Property<T> property, BlockState state, JsonObject defaults, JsonObject allowed) {
        defaults.addProperty(property.getName(),property.getName(state.getValue(property)));
        JsonArray values=new JsonArray();
        for(T value:property.getPossibleValues()) values.add(property.getName(value));
        allowed.add(property.getName(),values);
    }
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        String target=System.getenv("AEROWORLD_NATIVE_REGISTRY");
        if(target==null || written || !(Minecraft.getInstance().screen instanceof TitleScreen)) return;
        written=true;
        try {
            JsonArray rows=new JsonArray();
            for(Block block:BuiltInRegistries.BLOCK) {
                JsonObject row=new JsonObject(),defaults=new JsonObject(),allowed=new JsonObject();
                row.addProperty("id",BuiltInRegistries.BLOCK.getKey(block).toString());
                BlockState state=block.defaultBlockState();
                for(Property<?> property:block.getStateDefinition().getProperties()) writeProperty(property,state,defaults,allowed);
                row.add("default",defaults);row.add("allowed",allowed);rows.add(row);
            }
            JsonObject root=new JsonObject();root.addProperty("count",rows.size());root.add("blocks",rows);
            Path path=Path.of(target);Files.createDirectories(path.getParent());Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(root));
            System.out.println("AEROWORLD_NATIVE_REGISTRY_WRITTEN "+rows.size());
        } catch(Exception e) { throw new IllegalStateException("Native registry export failed",e); }
    }
}
