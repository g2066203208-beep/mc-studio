package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Vector3f;

/** Native custom mesh: asymmetrical glossy mud, not a recolored vanilla creature or an invisible effect. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class AbyssMudShadeRenderer extends EntityRenderer<AbyssMudShade> {
 private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/abyss_mud_shade.png");
 private static final RenderType SURFACE=RenderType.entityCutoutNoCull(SKIN);
 private static final int SIDES=8;
 private static final float ANGLE=(float)(Math.PI*2/SIDES);
 private static final float[] RING_Z={-.88f,-.63f,-.24f,.19f,.48f,.64f};
 private static final float[] RING_X={.09f,.28f,.54f,.43f,.28f,.12f};
 private static final float[] RING_Y={.075f,.14f,.32f,.36f,.23f,.11f};
 private static final float[] RING_HEIGHT={.10f,.20f,.35f,.39f,.30f,.25f};

 private AbyssMudShadeRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.45f;}
 @SubscribeEvent @SuppressWarnings("unchecked") public static void register(EntityRenderersEvent.RegisterRenderers e){
  BuiltInRegistries.ENTITY_TYPE.getOptional(AbyssMudShade.ID).ifPresent(t->e.registerEntityRenderer((EntityType<AbyssMudShade>)t,AbyssMudShadeRenderer::new));
 }
 @Override public ResourceLocation getTextureLocation(AbyssMudShade shade){return SKIN;}

 @Override public void render(AbyssMudShade shade,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int suppliedLight){
  float age=shade.tickCount+partial,blend=shade.phaseBlend(partial);
  var phase=shade.phase();float reach=phase==AbyssMudShade.Phase.GRAPPLE?blend:phase==AbyssMudShade.Phase.SINK?1-blend:0;
  float sink=phase==AbyssMudShade.Phase.SINK?blend:0;
  float pulse=.5f+.5f*Mth.sin(age*.54f);
  int packed=LightTexture.pack(Math.max(5,LightTexture.block(suppliedLight)),LightTexture.sky(suppliedLight));
  var out=buffers.getBuffer(SURFACE);
  pose.pushPose();
  pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,shade.yRotO,shade.getYRot())));
  pose.translate(0,0,-.03*reach);
  pose.scale(1+sink*.48f,1+reach*.33f-sink*.42f,1+sink*.26f);
  surface(pose.last(),out,age,reach,sink,pulse,shade.signal(),packed);
  for(int i=0;i<6;i++)tendril(pose.last(),out,age,i,reach,sink,packed);
  pose.popPose();
  super.render(shade,yaw,partial,pose,buffers,suppliedLight);
 }

 private static void surface(PoseStack.Pose pose,VertexConsumer out,float time,float reach,float sink,float pulse,boolean signal,int light){
  Vector3f[][] points=new Vector3f[RING_Z.length][SIDES];
  for(int ring=0;ring<RING_Z.length;ring++){
   float wave=Mth.sin(time*.28f-ring*.82f);
   for(int i=0;i<SIDES;i++){
    float a=i*ANGLE;
    float crag=1+.13f*Mth.sin(ring*3.6f+i*2.94f);
    float x=RING_X[ring]*Mth.cos(a)*crag*(1+wave*.055f)+.046f*wave;
    float y=Math.max(.065f,RING_HEIGHT[ring]+RING_Y[ring]*Mth.sin(a)*crag*(1+pulse*.038f));
    if(ring>=3)y+=reach*(ring-2)*.036f;
    points[ring][i]=new Vector3f(x,y,RING_Z[ring]+wave*.024f-sink*.08f);
   }
  }
  for(int ring=0;ring<RING_Z.length-1;ring++)for(int i=0;i<SIDES;i++){
   int q=(i+1)%SIDES;
   int tile=i==1||i==2?1:(i==0||i==3)?2:(ring+i)%4==0?2:0;
   quad(pose,out,points[ring][i],points[ring+1][i],points[ring+1][q],points[ring][q],tile,light);
  }
  for(int terminal:new int[]{0,RING_Z.length-1}){
   for(int i=0;i<SIDES;i+=2)quad(pose,out,points[terminal][i],points[terminal][(i+1)%SIDES],points[terminal][(i+2)%SIDES],
       new Vector3f(0,RING_HEIGHT[terminal]+(terminal==0?0:reach*.11f),RING_Z[terminal]),0,light);
  }
  // A single moving fissure, not eyes: dark teal by default, momentary muted signal when the mud loosens.
  int seam=signal?3:2;int vein=signal?LightTexture.pack(8,LightTexture.sky(light)):light;
  float y=.46f+reach*.11f+pulse*.018f;
  quad(pose,out,new Vector3f(-.185f,y-.06f,.601f),new Vector3f(.16f,y-.028f,.615f),
      new Vector3f(.05f,y+.033f,.565f),new Vector3f(-.12f,y+.02f,.572f),seam,vein);
 }

 private static void tendril(PoseStack.Pose pose,VertexConsumer out,float time,int i,float reach,float sink,int light){
  int side=(i&1)==0?-1:1,rank=i/2;
  float t=time*(.33f+rank*.03f)+i*1.6f;
  float phase=Mth.sin(t),alternate=Mth.cos(t+1.35f);
  float rootZ=-.55f+rank*.49f,sweep=phase*.23f;
  float forward=rank==2?reach*.65f:reach*.23f;
  var root=new Vector3f(side*(.15f+rank*.052f),.135f+reach*.13f,rootZ);
  var bend=new Vector3f(side*(.46f+rank*.083f+alternate*.13f+sink*.15f),Math.max(.08f,.18f+phase*.11f+forward*.68f),
      rootZ-.11f+sweep+forward*.42f);
  var tip=new Vector3f(side*(.72f+rank*.11f+phase*.20f+sink*.25f),Math.max(.055f,.077f+alternate*.11f+forward),
      rootZ-.27f+sweep*1.28f+forward);
  tapered(pose,out,root,bend,.122f-rank*.01f,.079f,2,light);
  tapered(pose,out,bend,tip,.084f,.023f,rank==2?1:0,light);
 }

 private static void tapered(PoseStack.Pose pose,VertexConsumer out,Vector3f a,Vector3f b,float aw,float bw,int tile,int light){
  var dir=new Vector3f(b).sub(a);if(dir.lengthSquared()<1e-6f)return;dir.normalize();
  var bitangent=new Vector3f(dir.z,0,-dir.x);if(bitangent.lengthSquared()<.01f)bitangent.set(1,0,0);bitangent.normalize();
  var vertical=new Vector3f(dir).cross(bitangent).normalize();
  for(int i=0;i<6;i++){
   float r=i*(float)(Math.PI/3),s=(i+1)*(float)(Math.PI/3);
   quad(pose,out,tubePoint(a,bitangent,vertical,r,aw),tubePoint(b,bitangent,vertical,r,bw),
       tubePoint(b,bitangent,vertical,s,bw),tubePoint(a,bitangent,vertical,s,aw),tile,light);
  }
 }
 private static Vector3f tubePoint(Vector3f p,Vector3f across,Vector3f vertical,float r,float scale){
  return new Vector3f(p).fma(Mth.cos(r)*scale,across).fma(Mth.sin(r)*scale*.66f,vertical);
 }
 private static void quad(PoseStack.Pose pose,VertexConsumer out,Vector3f a,Vector3f b,Vector3f c,Vector3f d,int tile,int light){
  var normal=new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
  if(normal.lengthSquared()<1e-8f)return;
  normal.normalize();
  float u=(tile&1)*.5f+.021f,v=(tile>>1)*.5f+.021f;
  vertex(pose,out,a,normal,u,v,light);vertex(pose,out,b,normal,u+.458f,v,light);
  vertex(pose,out,c,normal,u+.458f,v+.458f,light);vertex(pose,out,d,normal,u,v+.458f,light);
 }
 private static void vertex(PoseStack.Pose pose,VertexConsumer out,Vector3f p,Vector3f n,float u,float v,int light){
  out.addVertex(pose,p.x,p.y,p.z).setColor(255,255,255,255).setUv(u,v)
    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x,n.y,n.z);
 }
}
