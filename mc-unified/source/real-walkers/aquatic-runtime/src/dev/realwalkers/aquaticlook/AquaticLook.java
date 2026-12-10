package dev.realwalkers.aquaticlook;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import java.io.*;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

@Mod(value="aquaticlook", dist=Dist.CLIENT)
public final class AquaticLook {
    static final String[] KEYS={"mantis_shrimp","pistol_shrimp","eel","starfish","axolotl","jellyfish","whale","octopus","orca","turtle","puffer","squid","dolphin","shark","crocodile","mermaid","angler","guardian"};
    private static final int MERMAID=15;
    private static final Logger LOG=LogUtils.getLogger();
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("aquaticlook","textures/white.png");
    private static final RenderType MATERIAL=RenderType.entityCutout(WHITE);
    private final Part[][][] meshes;
    private int selected = -1;
    private boolean firstDraw;
    private boolean lastColossusFirstPerson;
    private boolean checkRestoredLegs;
    private final IdentityHashMap<PlayerModel<AbstractClientPlayer>, ArrayDeque<LegVisibility>> legScopes = new IdentityHashMap<>();

    public AquaticLook(IEventBus modBus) {
        meshes=new Part[KEYS.length][][];
        loadTier(0,"original-tier03.bin",0x41513033);
        loadTier(3,"recovery-tier04.bin",0x41513034);
        loadTier(6,"colossi-tier06.bin",0x41513036);
        loadTier(9,"approved-tier01.bin",0x41513031);
        loadTier(12,"approved-tier02.bin",0x41513032);
        loadTier(15,"approved-tier05.bin",0x41513035);
        LOG.info("Aquaticlook: loaded all 36 approved accessory meshes, six tiers");
        modBus.addListener(this::layers);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::beforePlayer);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::afterPlayer);
    }

    private void loadTier(int offset,String resource,int magic) {
        try (InputStream in=AquaticLook.class.getResourceAsStream("/assets/aquaticlook/models/"+resource)) {
            if(in==null)throw new IOException("Missing source mesh: "+resource);
            System.arraycopy(decode(in,magic),0,meshes,offset,3);
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }

    private void layers(EntityRenderersEvent.AddLayers event) {
        int attached=0;
        for (PlayerSkin.Model model : event.getSkins()) {
            if (event.getSkin(model) instanceof PlayerRenderer r) { r.addLayer(new LookLayer(r)); attached++; }
        }
        LOG.info("Aquaticlook: installed accessory layer on {} vanilla skin renderers",attached);
    }

    private void beforePlayer(RenderPlayerEvent.Pre event) {
        if(event.getEntity()!=Minecraft.getInstance().player || event.getEntity().isSpectator() || event.isCanceled())return;
        var model=event.getRenderer().getModel();
        if(checkRestoredLegs && selected!=MERMAID) {
            checkRestoredLegs=false;
            LOG.info("Aquaticlook: baseline after mermaid leftLeg={} rightLeg={} leftPants={} rightPants={}",
                model.leftLeg.visible,model.rightLeg.visible,model.leftPants.visible,model.rightPants.visible);
        }
        if(selected!=MERMAID)return;
        legScopes.computeIfAbsent(model,m->new ArrayDeque<>()).push(new LegVisibility(
            model.leftLeg.visible,model.rightLeg.visible,model.leftPants.visible,model.rightPants.visible));
        model.leftLeg.visible=false;
        model.rightLeg.visible=false;
        model.leftPants.visible=false;
        model.rightPants.visible=false;
    }

    private void afterPlayer(RenderPlayerEvent.Post event) {
        if(event.getEntity()!=Minecraft.getInstance().player)return;
        var model=event.getRenderer().getModel();
        var stack=legScopes.get(model);
        if(stack==null || stack.isEmpty())return;
        var previous=stack.pop();
        model.leftLeg.visible=previous.leftLeg;
        model.rightLeg.visible=previous.rightLeg;
        model.leftPants.visible=previous.leftPants;
        model.rightPants.visible=previous.rightPants;
        if(stack.isEmpty())legScopes.remove(model);
    }

    private record LegVisibility(boolean leftLeg, boolean rightLeg, boolean leftPants, boolean rightPants) {}

    private void commands(RegisterClientCommandsEvent event) {
        var root=Commands.literal("aquaticlook").executes(c->{
            c.getSource().sendSuccess(()->Component.literal("/aquaticlook mantis_shrimp | pistol_shrimp | eel | starfish | axolotl | jellyfish | whale | octopus | orca | turtle | puffer | squid | dolphin | shark | crocodile | mermaid | angler | guardian | off"),false);
            return 1;
        });
        for(int i=0;i<KEYS.length;i++) {
            final int look=i;
            root.then(Commands.literal(KEYS[i]).executes(c->select(c.getSource(),look)));
        }
        root.then(Commands.literal("off").executes(c->select(c.getSource(),-1)));
        event.getDispatcher().register(root);
        LOG.info("Aquaticlook: client command /aquaticlook registered");
    }

    private int select(net.minecraft.commands.CommandSourceStack source,int look) {
        if(selected==MERMAID && look!=MERMAID)checkRestoredLegs=true;
        selected=look;
        firstDraw=false;
        lastColossusFirstPerson=false;
        final String name=look < 0 ? "off" : KEYS[look];
        source.sendSuccess(()->Component.literal("Aquatic look: "+name),false);
        LOG.info("Aquaticlook: selected {}",name);
        return 1;
    }

    static Part[][][] decode(InputStream input,int magic) throws IOException {
        var in=new DataInputStream(new BufferedInputStream(input));
        if(in.readInt()!=magic) throw new IOException("Invalid accessory geometry signature");
        Part[][][] meshes=new Part[3][2][];
        for(int form=0;form<3;form++)for(int slim=0;slim<2;slim++) {
            if(in.readUnsignedByte()!=form || in.readUnsignedByte()!=slim)
                throw new IOException("Unexpected form or body in geometry");
            int nop=in.readUnsignedByte();
            if(nop<1 || nop>24 || (magic==0x41513033 && nop!=(form==0?4:form==1?3:2)))throw new IOException("Missing parts");
            Part[] parts=new Part[nop];
            for(int j=0;j<nop;j++) {
                int bone=in.readUnsignedByte(), n=in.readUnsignedShort();
                if(bone>3 || n<1 || n>5000)throw new IOException("Invalid original geometry count");
                int[] color=new int[n];
                byte[] normal=new byte[3*n];
                short[] quad=new short[12*n];
                for(int i=0;i<n;i++) {
                    color[i]=in.readInt();
                    in.readFully(normal,i*3,3);
                    for(int k=0;k<12;k++) quad[12*i+k]=in.readShort();
                }
                parts[j]=new Part(bone,color,normal,quad);
            }
            meshes[form][slim]=parts;
        }
        if(in.read()!=-1)throw new IOException("Extra original geometry");
        return meshes;
    }

    record Part(int bone,int[] color,byte[] normal,short[] quads) {}

    private final class LookLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        LookLayer(PlayerRenderer renderer) { super(renderer); }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                    float limbSwing,float limbSwingAmount,float tick,float age,float netYaw,float pitch) {
            if(selected<0 || player!=Minecraft.getInstance().player || player.isInvisible() || player.isSpectator())return;
            // Colossus headgear is world/player geometry, not a first-person
            // overlay. Explicitly exclude it even if a camera mod dispatches
            // the local player renderer in first-person.
            if(selected>=6 && selected<=8 && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                if(!lastColossusFirstPerson) {
                    LOG.info("Aquaticlook: suppressed {} colossus mesh in first-person",KEYS[selected]);
                    lastColossusFirstPerson=true;
                }
                return;
            }
            lastColossusFirstPerson=false;
            var model=getParentModel();
            boolean slim=player.getSkin().model()==PlayerSkin.Model.SLIM;
            VertexConsumer consumer=buffers.getBuffer(MATERIAL);
            Part[] parts=meshes[selected][slim?1:0];
            for(Part part : parts) {
                ModelPart bone=switch(part.bone){case 1->model.head;case 2->model.rightArm;case 3->model.leftArm;default->model.body;};
                if(!bone.visible) continue;
                pose.pushPose();
                bone.translateAndRotate(pose);
                var p=pose.last();
                for(int face=0;face<part.color.length;face++) {
                    int f=12*face,n=3*face;
                    for(int i=f;i<f+12;i+=3) {
                        consumer.addVertex(p,part.quads[i]/256f,part.quads[i+1]/256f,part.quads[i+2]/256f)
                            .setColor(part.color[face]).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(p,part.normal[n],part.normal[n+1],part.normal[n+2]);
                    }
                }
                pose.popPose();
            }
            if(!firstDraw) {
                firstDraw=true;
                if(selected==MERMAID) LOG.info("Aquaticlook: mermaid base leftLeg={} rightLeg={} leftPants={} rightPants={}; head={} body={}",
                    model.leftLeg.visible,model.rightLeg.visible,model.leftPants.visible,model.rightPants.visible,model.head.visible,model.body.visible);
                LOG.info("Aquaticlook: submitted {} {} mesh ({} parts)",KEYS[selected],slim?"Alex":"Steve",parts.length);
            }
        }
    }
}
