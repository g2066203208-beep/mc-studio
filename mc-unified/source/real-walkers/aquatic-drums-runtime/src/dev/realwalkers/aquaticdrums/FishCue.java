package dev.realwalkers.aquaticdrums;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Low-cost item displays for the seven notes. Each uses one item with eight static models. */
public final class FishCue {
    private static final int COUNT=7, FRAMES=8;
    public static final float PIXEL_WORLD=1f/128f;
    private static final List<DeferredItem<Item>> ITEMS=new ArrayList<>(COUNT);
    private FishCue(){}

    public static void register(DeferredRegister.Items registry) {
        if(!ITEMS.isEmpty())throw new IllegalStateException("Fish cue items already registered");
        for(int tier=0;tier<COUNT;tier++)
            ITEMS.add(registry.registerSimpleItem("fish_cue_"+tier,new Item.Properties().stacksTo(1)));
    }

    private static final class Geometry {
        static final int[][] METRICS=read();
        private static int[][] read() {
            try(var in=FishCue.class.getResourceAsStream("/assets/aquaticdrums/fish_cues.json")) {
                if(in==null)throw new IllegalStateException("Missing fish cues");
                var rows=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonArray();
                if(rows.size()!=COUNT)throw new IllegalStateException("Incomplete fish cues");
                int[][] out=new int[COUNT][2];
                for(int i=0;i<COUNT;i++){
                    var row=rows.get(i).getAsJsonObject();
                    if(row.get("tier").getAsInt()!=i)throw new IllegalStateException("Disordered fish cues");
                    out[i][0]=row.get("length").getAsInt();
                    out[i][1]=row.get("span").getAsInt();
                }
                return out;
            }catch(Exception e){throw new IllegalStateException("Invalid fish geometry",e);}
        }
    }

    public static ItemStack stack(int tier){return stack(tier,0);}
    public static ItemStack stack(int tier,int frame) {
        var result=new ItemStack(ITEMS.get(tier).get());
        int f=Math.floorMod(frame,FRAMES);
        if(f!=0)result.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(f));
        return result;
    }

    /** Restores the proportions of a normalized 14-pixel Minecraft model. */
    public static float displayScale(int tier){return PIXEL_WORLD*16f*Geometry.METRICS[tier][1]/14f;}

    /** Add to the impact Y to keep the down-facing tip pinned at the scoring line. */
    public static float tipOffset(int tier){return PIXEL_WORLD*Geometry.METRICS[tier][0]*.5f;}
}
