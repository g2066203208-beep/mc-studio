package dev.aeroprobe;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.realwalkers.city.FlatRoadPedestrian;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;

/** Uses the NPC's own Minecraft skin UVs. Authored chest equipment takes priority over body shape. */
final class RoadNpcBodyLayer extends RenderLayer<FlatRoadPedestrian,PlayerModel<FlatRoadPedestrian>> {
    private final RoadNpcRenderer owner;
    private final ModelPart base=panel(19,19), jacket=panel(19,35);
    private final LinkedHashMap<UUID,Motion> states=new LinkedHashMap<>(32,.75f,true);
    private Level world;
    private static boolean dressedLogged, bareLogged, movingLogged;
    private static final class Motion { int tick=-1; double x,y,z; float prev, offset, speed; }
    RoadNpcBodyLayer(RoadNpcRenderer owner){super(owner);this.owner=owner;}
    private static ModelPart panel(int u,int v){
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("front",CubeListBuilder.create().texOffs(u,v)
            .addBox(-3.7f,1,-2.48f,7.4f,4.75f,1),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }
    @Override public void render(PoseStack stack, MultiBufferSource out,int light,FlatRoadPedestrian npc,
          float swing,float amount,float partial,float age,float yaw,float pitch){
        if(world!=npc.level()){states.clear();world=npc.level();}
        if(!npc.femaleAppearance()||npc.isBaby()||npc.isInvisible()||!RoadNpcPlayerModCompat.bodyAllowed())return;
        boolean proof=Boolean.getBoolean("godone.npcAppearanceProof");
        if(!npc.getItemBySlot(EquipmentSlot.CHEST).isEmpty()){
            if(proof&&!dressedLogged){dressedLogged=true;System.out.println("GODONE_NPC_APPEARANCE_ARMOR body_hidden=true uuid="+npc.getUUID());}
            return;
        }
        if(!getParentModel().body.visible)return;
        var m=states.computeIfAbsent(npc.getUUID(),key->new Motion());
        if(states.size()>128){var it=states.entrySet().iterator();it.next();it.remove();}
        if(m.tick!=npc.tickCount){
            int dt=npc.tickCount-m.tick;
            m.prev=m.offset;
            if(m.tick<0||dt>4||npc.isPassenger()||npc.isInWater()){
                m.prev=m.offset=m.speed=0;
            }else{
                double dx=npc.getX()-m.x, dy=npc.getY()-m.y, dz=npc.getZ()-m.z;
                double travel=Math.sqrt(dx*dx+dz*dz);
                if(travel>1.2||Math.abs(dy)>1){m.prev=m.offset=m.speed=0;}
                else{
                    float input=(float)Math.min(.24, Math.abs(dy)*1.6+travel*.33);
                    m.speed=(m.speed+(input-m.offset)*.26f)*.67f;
                    m.offset=Math.max(-.09f,Math.min(.26f,m.offset+m.speed));
                }
            }
            m.x=npc.getX();m.y=npc.getY();m.z=npc.getZ();m.tick=npc.tickCount;
        }
        var skin=owner.getTextureLocation(npc);
        float bend=m.prev+(m.offset-m.prev)*partial;
        stack.pushPose();
        try {
            getParentModel().body.translateAndRotate(stack);
            stack.translate(0,bend/16.0,0);
            base.render(stack,out.getBuffer(RenderType.entityCutoutNoCull(skin)),light,OverlayTexture.NO_OVERLAY);
            if(getParentModel().jacket.visible){
                stack.translate(0,0,-.26/16.0);
                jacket.render(stack,out.getBuffer(RenderType.entityTranslucent(skin)),light,OverlayTexture.NO_OVERLAY);
            }
            if(proof&&!bareLogged){bareLogged=true;System.out.println("GODONE_NPC_APPEARANCE_SKIN uuid="+npc.getUUID()+" own_texture="+skin);}
            if(proof&&!movingLogged&&Math.abs(bend)>.005){movingLogged=true;System.out.println("GODONE_NPC_APPEARANCE_MOTION uuid="+npc.getUUID()+" displacement="+bend);}
        } finally {stack.popPose();}
    }
}
