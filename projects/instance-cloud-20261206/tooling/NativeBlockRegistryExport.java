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
    private static JsonObject shape(net.minecraft.world.phys.shapes.VoxelShape shape) {
        JsonObject out=new JsonObject(); JsonArray boxes=new JsonArray();
        for(var a:shape.toAabbs()) {
            JsonArray box=new JsonArray();
            for(double v:new double[]{a.minX,a.minY,a.minZ,a.maxX,a.maxY,a.maxZ}) box.add(v);
            boxes.add(box);
        }
        out.add("boxes_block_units",boxes);
        if(!shape.isEmpty()) {
            var a=shape.bounds(); JsonArray bounds=new JsonArray();
            for(double v:new double[]{a.minX,a.minY,a.minZ,a.maxX,a.maxY,a.maxZ}) bounds.add(v);
            out.add("bounds_block_units",bounds);
        }
        return out;
    }
    private static JsonObject measure(BlockState state) {
        JsonObject out=new JsonObject(), props=new JsonObject(), ignored=new JsonObject();
        for(Property<?> p:state.getProperties()) writeProperty(p,state,props,ignored);
        out.add("properties",props);
        var world=net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        var pos=net.minecraft.core.BlockPos.ZERO;
        try {out.add("collision",shape(state.getCollisionShape(world,pos)));} catch(Exception e){out.addProperty("collision_error",e.toString());}
        try {out.add("outline",shape(state.getShape(world,pos)));} catch(Exception e){out.addProperty("outline_error",e.toString());}
        try {out.add("support",shape(state.getBlockSupportShape(world,pos)));} catch(Exception e){out.addProperty("support_error",e.toString());}
        out.addProperty("scenario","empty_block_getter");
        out.addProperty("dynamic_range","unknown");
        out.addProperty("render_geometry","not_measured");
        return out;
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
                if(BuiltInRegistries.BLOCK.getKey(block).getNamespace().startsWith("yuushya")) { JsonArray states=new JsonArray(); for(BlockState s:block.getStateDefinition().getPossibleStates()) states.add(measure(s)); row.add("states",states); }
                row.add("default",defaults);row.add("allowed",allowed);rows.add(row);
            }
            JsonObject root=new JsonObject();root.addProperty("count",rows.size());root.add("blocks",rows);
            JsonArray items=new JsonArray(); for(var item:BuiltInRegistries.ITEM) { JsonObject entry=new JsonObject(); entry.addProperty("id",BuiltInRegistries.ITEM.getKey(item).toString()); entry.addProperty("translation_key",item.getDescriptionId()); if(item instanceof net.minecraft.world.item.BlockItem bi) entry.addProperty("block_id",BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString()); items.add(entry); } root.add("items",items); root.addProperty("item_count",items.size());
            Path path=Path.of(target);Files.createDirectories(path.getParent());Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(root));
            System.out.println("AEROWORLD_NATIVE_REGISTRY_WRITTEN "+rows.size());
        } catch(Exception e) { throw new IllegalStateException("Native registry export failed",e); }
    }
}
