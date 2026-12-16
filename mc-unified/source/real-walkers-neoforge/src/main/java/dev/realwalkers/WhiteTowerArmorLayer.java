package dev.realwalkers;

import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

final class WhiteTowerArmorLayer<E extends LivingEntity,M extends HumanoidModel<E>> extends RenderLayer<E,M>{
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static final int[] WEARS={0,1,1,1,2,2,3,3};
    private static final ResourceLocation SOURCE=ResourceLocation.fromNamespaceAndPath("realwalkers","white_tower/equipment.json");
    private record SetMesh(ResourceLocation atlas,float[][] parts){}
    private static SetMesh[] sets;
    private static boolean failed;
    WhiteTowerArmorLayer(RenderLayerParent<E,M> parent){super(parent);}

    static boolean ready(){
        if(sets!=null)return true;
        if(failed)return false;
        try(var stream=Minecraft.getInstance().getResourceManager().open(SOURCE);
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
            var list=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("variants");
            if(list.size()!=6)throw new IllegalArgumentException("expected six original armor outfits");
            var loaded=new SetMesh[6];var b64=Base64.getDecoder();
            for(int i=0;i<6;i++){
                var item=list.get(i).getAsJsonObject();
                var pos=item.getAsJsonArray("parts");
                if(pos.size()!=8)throw new IllegalArgumentException("invalid armor segments");
                float[][] parts=new float[8][];
                int count=0;
                for(int j=0;j<8;j++){
                    byte[] raw=b64.decode(pos.get(j).getAsString());
                    if(raw.length%96!=0||raw.length>192000)throw new IllegalArgumentException("invalid armor triangles");
                    var buf=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                    var a=new float[buf.remaining()];buf.get(a);
                    for(float v:a)if(!Float.isFinite(v))throw new IllegalArgumentException("invalid armor coordinates");
                    parts[j]=a;count+=a.length/8;
                }
                if(count!=item.get("count").getAsInt())throw new IllegalArgumentException("missing armor vertices");
                var tex=ResourceLocation.fromNamespaceAndPath("realwalkers","white_tower_atlas_"+i);
                Minecraft.getInstance().getTextureManager().register(tex,
                    new DynamicTexture(NativeImage.read(b64.decode(item.get("texture").getAsString()))));
                loaded[i]=new SetMesh(tex,parts);
            }
            sets=loaded;LogUtils.getLogger().info("GODONE_WHITE_TOWER_MESH_READY variants={}",loaded.length);
            return true;
        }catch(Exception e){failed=true;LogUtils.getLogger().error("Godone White Tower outfit assets did not load",e);return false;}
    }

    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,E actor,float swing,float amt,
                                 float partial,float age,float yaw,float pitch){
        if(actor.isInvisible())return;
        int[] selected=new int[4];boolean any=false;
        for(int i=0;i<4;i++){selected[i]=WhiteTowerArmor.variant(actor.getItemBySlot(SLOTS[i]));any|=selected[i]>=0;}
        if(!any||!ready())return;
        var m=getParentModel();
        ModelPart[] transforms={m.head,m.body,m.rightArm,m.leftArm,m.rightLeg,m.leftLeg,m.rightLeg,m.leftLeg};
        float[] dx={0,0,-5,5,-1.9f,1.9f,-1.9f,1.9f},dy={0,0,2,2,12,12,12,12};
        for(int i=0;i<8;i++){
            int variant=selected[WEARS[i]];if(variant<0)continue;
            var mesh=sets[variant];float[] data=mesh.parts[i];
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(mesh.atlas));
            pose.pushPose();transforms[i].translateAndRotate(pose);
            var mat=pose.last();
            for(int n=0;n<data.length;n+=24){
                // Minecraft's entity pipeline accepts quads; duplicate the third vertex to draw each triangle.
                for(int v=0;v<4;v++){
                    int k=n+Math.min(v,2)*8;
                    out.addVertex(mat,(data[k]-dx[i])/16,(data[k+1]-dy[i])/16,data[k+2]/16)
                       .setColor(-1).setUv(data[k+3],data[k+4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                       .setNormal(mat,data[k+5],data[k+6],data[k+7]);
                }
            }
            pose.popPose();
        }
    }
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class InventoryModels{
        @SubscribeEvent public static void icons(ModelEvent.ModifyBakingResult event){
            var models=event.getModels();
            for(int slot=0;slot<4;slot++){
                var icon=models.get(ModelResourceLocation.inventory(ResourceLocation.withDefaultNamespace("iron_"+WhiteTowerArmor.SLOTS[slot])));
                if(icon==null)continue;
                for(int a=0;a<6;a++)models.put(ModelResourceLocation.inventory(ResourceLocation.fromNamespaceAndPath("realwalkers",WhiteTowerArmor.id(a,slot))),icon);
            }
        }
    }
}
