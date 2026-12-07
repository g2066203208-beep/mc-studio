package dev.reme.workshop;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Baseline measurements only: no claim of world-context or dynamic renderer completeness. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class YuushyaKnowledgeExport {
    private static boolean written;
    private static final Gson GSON=new GsonBuilder().serializeNulls().create();
    private static final String NS="yuushya";
    private static final long[] SEEDS={0,1,17,42,12345};
    private static final class Bounds {
        double[] min={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY};
        double[] max={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        void add(double x,double y,double z) {
            double[] v={x,y,z};
            for(int i=0;i<3;i++){
                if(!Double.isFinite(v[i]))throw new IllegalArgumentException("Non-finite geometry");
                min[i]=Math.min(min[i],v[i]);max[i]=Math.max(max[i],v[i]);
            }
        }
        void add(AABB a){add(a.minX,a.minY,a.minZ);add(a.maxX,a.maxY,a.maxZ);}
        void add(Bounds b){if(b.valid()){add(b.min[0],b.min[1],b.min[2]);add(b.max[0],b.max[1],b.max[2]);}}
        boolean valid(){return Double.isFinite(min[0]);}
        JsonElement json(){
            if(!valid())return JsonNull.INSTANCE;
            JsonObject j=new JsonObject();
            j.add("min",GSON.toJsonTree(min));j.add("max",GSON.toJsonTree(max));
            double[] d=new double[3],m=new double[3];
            for(int i=0;i<3;i++){d[i]=max[i]-min[i];m[i]=d[i]*16;}
            j.add("size_blocks",GSON.toJsonTree(d));j.add("size_model_units",GSON.toJsonTree(m));return j;
        }
    }
    private static <T extends Comparable<T>> String property(BlockState s,Property<T> p){return p.getName(s.getValue(p));}
    private static JsonObject state(BlockState s){
        JsonObject j=new JsonObject();
        for(Property<?> p:s.getProperties())j.addProperty(p.getName(),property(s,p));
        return j;
    }
    private static String error(Throwable t){return t.getClass().getSimpleName()+": "+String.valueOf(t.getMessage());}
    private static JsonObject shape(Supplier<VoxelShape> f,Bounds aggregate){
        JsonObject j=new JsonObject();JsonArray boxes=new JsonArray();Bounds b=new Bounds();
        try{
            for(AABB a:f.get().toAabbs()){
                boxes.add(GSON.toJsonTree(new double[]{a.minX,a.minY,a.minZ,a.maxX,a.maxY,a.maxZ}));b.add(a);
            }
            aggregate.add(b);j.addProperty("status","measured_empty_world_context");
            j.add("aabbs",boxes);j.add("bounds",b.json());
        }catch(RuntimeException|LinkageError e){j.addProperty("status","unknown");j.addProperty("error",error(e));}
        return j;
    }
    private static JsonObject model(BlockState s,Bounds aggregate){
        JsonObject j=new JsonObject();Bounds b=new Bounds();int count=0;
        if(s.getRenderShape()!=RenderShape.MODEL){j.addProperty("status","non_baked_or_invisible");return j;}
        try{
            BakedModel m=Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
            if(m==Minecraft.getInstance().getModelManager().getMissingModel()){
                j.addProperty("status","missing_model");return j;
            }
            List<Direction> faces=new ArrayList<>(Arrays.asList(Direction.values()));faces.add(null);
            for(long seed:SEEDS)for(Direction face:faces){
                for(BakedQuad q:m.getQuads(s,face,RandomSource.create(seed))){
                    int[] v=q.getVertices();int stride=v.length/4;
                    if(v.length%4!=0||stride<3)throw new IllegalStateException("Unsupported vertex layout");
                    for(int k=0;k<4;k++){int p=k*stride;b.add(Float.intBitsToFloat(v[p]),Float.intBitsToFloat(v[p+1]),Float.intBitsToFloat(v[p+2]));}
                    count++;
                }
            }
            aggregate.add(b);j.addProperty("status",count==0?"no_sampled_quads":"sampled_baked_geometry");
            j.addProperty("quad_samples",count);j.add("bounds",b.json());
            j.addProperty("model_data_and_block_entity_renderers","not_measured");
        }catch(RuntimeException|LinkageError e){j.addProperty("status","unknown");j.addProperty("error",error(e));}
        return j;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        String target=System.getenv("YUUSHYA_KNOWLEDGE_EXPORT");
        if(target==null||written||!(Minecraft.getInstance().screen instanceof TitleScreen))return;
        written=true;
        System.out.println("YUUSHYA_KNOWLEDGE_STARTED");
        try{
            JsonArray blocks=new JsonArray(),items=new JsonArray();int states=0;
            for(Block block:BuiltInRegistries.BLOCK){
                var id=BuiltInRegistries.BLOCK.getKey(block);
                if(!id.getNamespace().equals(NS))continue;
                JsonObject row=new JsonObject();row.addProperty("id",id.toString());
                row.addProperty("translation_key",block.getDescriptionId());
                row.add("default_state",state(block.defaultBlockState()));
                row.add("usage",JsonNull.INSTANCE);row.addProperty("usage_status","needs_research");
                Bounds mb=new Bounds(),cb=new Bounds(),ob=new Bounds(),sb=new Bounds();
                JsonArray variants=new JsonArray();
                for(BlockState s:block.getStateDefinition().getPossibleStates()){
                    JsonObject v=new JsonObject();v.add("properties",state(s));
                    v.add("model",model(s,mb));
                    v.add("collision",shape(()->s.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO,CollisionContext.empty()),cb));
                    v.add("outline",shape(()->s.getShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO,CollisionContext.empty()),ob));
                    v.add("support",shape(()->s.getBlockSupportShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO),sb));
                    variants.add(v);states++;
                }
                row.add("states",variants);
                JsonObject maxima=new JsonObject();maxima.add("model",mb.json());maxima.add("collision",cb.json());
                maxima.add("outline",ob.json());maxima.add("support",sb.json());
                maxima.addProperty("status","union_of_successfully_sampled_baselines_not_proven_global_maximum");
                row.add("observed_maximum_envelopes",maxima);blocks.add(row);
                if(blocks.size()%100==0)System.out.println("YUUSHYA_KNOWLEDGE_PROGRESS blocks="+blocks.size()+" states="+states);
            }
            for(Item item:BuiltInRegistries.ITEM){
                var id=BuiltInRegistries.ITEM.getKey(item);
                if(!id.getNamespace().equals(NS))continue;
                JsonObject j=new JsonObject();j.addProperty("id",id.toString());j.addProperty("translation_key",item.getDescriptionId());
                if(item instanceof BlockItem bi)j.addProperty("placed_block",BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString());
                else{j.add("placed_block",JsonNull.INSTANCE);j.addProperty("world_collision_status","not_applicable");}
                j.add("usage",JsonNull.INSTANCE);j.addProperty("usage_status","needs_research");items.add(j);
            }
            if(blocks.isEmpty()||items.isEmpty())throw new IllegalStateException("Yuushya registry missing");
            JsonObject root=new JsonObject();root.addProperty("schema_version",1);root.addProperty("namespace",NS);
            root.addProperty("measurement_context","title_screen_empty_world; no neighbor context or block entities");
            root.addProperty("block_count",blocks.size());root.addProperty("item_count",items.size());
            root.addProperty("state_count",states);root.add("random_seeds",GSON.toJsonTree(SEEDS));
            root.add("blocks",blocks);root.add("items",items);
            Path path=Path.of(target);Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path,GSON.toJson(root));System.out.println("YUUSHYA_KNOWLEDGE_WRITTEN "+blocks.size()+" "+items.size()+" "+states);
        }catch(Exception e){throw new IllegalStateException("Yuushya knowledge export failed",e);}
    }
}
