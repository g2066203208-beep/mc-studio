package dev.cloudwindow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.cloudwindow.Preview.Cell;
import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.Opening;
import dev.cloudwindow.WindowGeometry.V;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.WriteMaskStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class PreviewClient {
   private static final boolean SHADER_APERTURE=Boolean.getBoolean("nativecloud.shaderBoundApertureQa");
   private static final boolean DEFERRED_SHADER_QA=Boolean.getBoolean("nativecloud.portalDeferredShaderQa");
   private record DeferredAperture(RenderLevelStageEvent event,net.minecraft.client.multiplayer.ClientLevel source,
       DetachedDestination destination, Opening opening,V camera,V origin,Preview preview,
       SplitAxisFlightQa.View split,double destinationY,List<Opening> paired) {}
   private static DeferredAperture deferred;
   private static DeferredAperture sourceDepthMask;
   private static final boolean SOURCE_DEPTH_QA=Boolean.getBoolean("nativecloud.portalSourceDepthQa");
   private static boolean sourceDepthReported;

   /** Iris has finished the source geometry, including entities, but has not begun its
    * screen-space passes or our nested destination draw. Save the visible part of one
    * paired pane in the source target's stencil, without changing source color or depth. */
   public static void captureSourceApertureMask(){
      if(!SOURCE_DEPTH_QA||!DEFERRED_SHADER_QA||PortalDestinationIris.inDestinationPass())return;
      sourceDepthMask=null;
      var next=deferred;
      var mc=Minecraft.getInstance();
      if(next==null||next.paired().size()!=1||mc.level!=next.source()||!next.destination().previewReady()
          ||!useDeferredShader()||GL11.glIsEnabled(GL11.GL_STENCIL_TEST))return;
      var target=mc.getMainRenderTarget();
      if(!target.isStencilEnabled())return;
      var sorting=RenderSystem.getVertexSorting();
      var projection=new Matrix4f(RenderSystem.getProjectionMatrix());
      var model=RenderSystem.getModelViewStack();
      int draw=GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      int read=GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
      model.pushMatrix();
      try{
         org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,target.frameBufferId);
         model.set(next.event().getModelViewMatrix());
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(next.event().getProjectionMatrix(),sorting);
         GL11.glEnable(GL11.GL_STENCIL_TEST);
         stampAperture(next.opening(),next.camera(),next.paired());
         sourceDepthMask=next;
      }finally{
         resetPortalStencilState();
         org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,draw);
         org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER,read);
         model.popMatrix();
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(projection,sorting);
      }
   }

   private static void stampAperture(Opening opening,V camera,List<Opening> paired){
      GL11.glStencilMask(128);
      GL11.glClearStencil(0);
      GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
      GL11.glStencilFunc(GL11.GL_ALWAYS,128,128);
      GL11.glStencilOp(GL11.GL_KEEP,GL11.GL_KEEP,GL11.GL_REPLACE);
      var out=BUFFERS.getBuffer(STENCIL_MASK);
      if(paired.isEmpty())quad(out,opening.corners(),camera,-1);
      else for(var pane:paired)quad(out,pane.corners(),camera,-1);
      BUFFERS.endBatch(STENCIL_MASK);
   }

   private static void resetPortalStencilState(){
      GL11.glStencilMask(255);
      GL11.glStencilFunc(GL11.GL_ALWAYS,0,255);
      GL11.glStencilOp(GL11.GL_KEEP,GL11.GL_KEEP,GL11.GL_KEEP);
      GL11.glDisable(GL11.GL_STENCIL_TEST);
   }
   private static boolean deferredReported;

   private static boolean useDeferredShader() {
      if(!DEFERRED_SHADER_QA)return false;
      try{return net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse();}
      catch(LinkageError ignored){return false;}
   }

   /** View-only experiment. Runs after Iris composites the source, before the hand/HUD.
    * This does not provide a second Iris pipeline or a seamless crossing by itself. */
   public static void afterIrisWorldComposite() {
      if(!DEFERRED_SHADER_QA||PortalDestinationIris.inDestinationPass())return;
      DeferredAperture next=deferred;
      deferred=null;
      final boolean maskCaptured=next!=null&&sourceDepthMask==next;
      sourceDepthMask=null;
      if(next==null||!useDeferredShader())return;
      var mc=Minecraft.getInstance();
      if(mc.level!=next.source()||!next.destination().previewReady())return;
      if(next.split()==null?current!=next.preview():SplitAxisFlightQa.client!=next.split())return;
      int actual=GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      if(actual!=mc.getMainRenderTarget().frameBufferId)return;
      var originalProjection=new Matrix4f(RenderSystem.getProjectionMatrix());
      var sorting=RenderSystem.getVertexSorting();
      var modelView=RenderSystem.getModelViewStack();
      boolean drawn;
      modelView.pushMatrix();
      try{
         modelView.set(next.event().getModelViewMatrix());
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(next.event().getProjectionMatrix(),sorting);
         if(next.paired().isEmpty()){
            double destY=next.destinationY();
            RenderTarget nativeView=PortalDestinationIris.render(next.event(),next.destination(),
               next.origin().x()-next.preview().targetX(),next.origin().y()-destY,next.origin().z()-next.preview().targetZ());
            drawn=(!PortalDestinationIris.requested()||nativeView!=null)
               &&drawRealAperture(next.event(),mc,next.destination(),next.opening(),next.camera(),next.origin(),next.preview(),nativeView,
                   next.split()!=null&&(next.source().dimension()==Level.OVERWORLD?
                      next.camera().x()>next.origin().x():next.camera().x()<next.origin().x()),destY,List.of());
         }else{
            drawn=false;
            var rendered=new ArrayList<Opening>(next.paired().size());
            for(var pane:next.paired()){
               var origin=pairedRenderOrigin(next.origin(),pane);
               var exit=PairedFaces.opening(new V(next.preview().targetX(),next.destinationY(),next.preview().targetZ()),
                  PairedFaces.opposite(pane.face()));
               RenderTarget nativeView=PortalDestinationIris.render(next.event(),next.destination(),
                  origin.x()-next.preview().targetX(),origin.y()-next.destinationY(),origin.z()-next.preview().targetZ(),exit);
               if((!PortalDestinationIris.requested()||nativeView!=null)
                  &&drawRealAperture(next.event(),mc,next.destination(),pane,next.camera(),origin,next.preview(),nativeView,
                     false,next.destinationY(),List.of(pane),maskCaptured)){
                  if(maskCaptured&&!sourceDepthReported){
                     SHADER_LOG.info("PORTAL_SOURCE_DEPTH_MASK using source geometry stencil captured before Iris composite");
                     sourceDepthReported=true;
                  }
                  drawPairedCutFace(mc,next.destination(),pane,next.camera(),
                     new V(next.preview().targetX()-origin.x(),next.destinationY()-origin.y(),next.preview().targetZ()-origin.z()));
                  if(nativeView!=null)
                     PortalDestinationIris.captureApertureComparison(nativeView,mc.getMainRenderTarget(),next.source());
                  rendered.add(pane);
               }
            }
            drawn=!rendered.isEmpty();
            if(drawn)drawPairedSpectrum(rendered,next.camera());
         }
      }finally{
         modelView.popMatrix();
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(originalProjection,sorting);
      }
      if(!deferredReported){
         SHADER_LOG.info("PORTAL_DEFERRED_QA after Iris composite: mesh paint attempted={}, source={}, framebuffer={}",
            drawn,next.source().dimension().location(),actual);
         deferredReported=true;
      }
   }

   private static int lastShaderFramebuffer=-1,lastShaderStencilBits=-1;
   private static boolean shaderTerrainReported;
   private static final org.slf4j.Logger SHADER_LOG=org.slf4j.LoggerFactory.getLogger("portal_shader_aperture");
   private static final boolean LEGACY_COVER = Boolean.getBoolean("nativecloud.legacyTransitionCover");
   private static Preview current;
   private static final boolean ROTATING_QA=Boolean.getBoolean("nativecloud.rotatingSeamPreviewQa");
   private static long rotatingStart=-1;
   private static int rotatingQuarter=-1;
   private static Preview recent;
   private static long lastOpen;
   private static long lastTargetDraw;
   private static long firstArrival;
   private static final ResourceLocation HEAVEN = ResourceLocation.fromNamespaceAndPath("angel_cloud_gate", "heaven");
   private static final RenderType MATERIAL = RenderType.create(
      "native_cloud_window_mesh",
      DefaultVertexFormat.POSITION_COLOR,
      Mode.TRIANGLES,
      262144,
      false,
      false,
      CompositeState.builder()
         .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
         .createCompositeState(false)
   );
   private static final RenderType STENCIL_MASK = RenderType.create(
      "native_cloud_gate_stencil",
      DefaultVertexFormat.POSITION_COLOR,
      Mode.TRIANGLES,
      256,
      false,
      false,
      CompositeState.builder()
         .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(new WriteMaskStateShard(false, false))
         .createCompositeState(false)
   );
   private static final ByteBufferBuilder BYTES = new ByteBufferBuilder(262144);
   private static final BufferSource BUFFERS = MultiBufferSource.immediate(BYTES);
   private static final int[][] FACES = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
   private static final float[] SHADE = new float[]{0.64F, 0.84F, 0.53F, 1.0F, 0.67F, 0.91F};

   static void receive(Preview var0) {
      if (current == null || !var0.open() || !var0.pane().equals(current.pane())) {
         rotatingStart=-1;
         rotatingQuarter=-1;
      }
      current = var0.open() ? var0 : null;
      if (var0.open()) {
         recent = var0;
         lastOpen = System.nanoTime();
         firstArrival = 0L;
      } else if (recent != null && recent.pane().equals(var0.pane())) {
         lastOpen = System.nanoTime();
      }
   }

   @SubscribeEvent
   public static void hideBlankTransition(Pre var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (LEGACY_COVER
         && var0.getScreen() instanceof ReceivingLevelScreen
         && var1.level != null
         && var1.player != null
         && recent != null
         && targetWorld(var1, recent)
         && System.nanoTime() - lastOpen <= 1150000000L) {
         if (System.nanoTime() - lastTargetDraw >= 250000000L) {
            drawReceivingScene(var0.getGuiGraphics(), var1);
         }

         var0.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void draw(RenderLevelStageEvent var0) {
      if(DEFERRED_SHADER_QA&&PortalDestinationIris.inDestinationPass())return;
      Minecraft var1 = Minecraft.getInstance();
      if (var0.getStage() == Stage.AFTER_ENTITIES
         && var1.level != null
         && var1.player != null) {
         if(DEFERRED_SHADER_QA)deferred=null;
         var split=SplitAxisFlightQa.client;
         if(split!=null&&split.faceMask()>=0&&(var1.level.dimension()==Level.OVERWORLD||var1.level.dimension()==Level.NETHER)){
            drawPaired(var0,var1,split);
            return;
         }
         if(SplitAxisFlightQa.ENABLED&&split!=null&&(var1.level.dimension()==Level.OVERWORLD||
           SplitAxisFlightQa.PHYSICAL&&var1.level.dimension()==Level.NETHER)&&useDeferredShader()){
            var target=SceneClient.splitDestination(split.session());
            V eye=NativeCloud.vec(var0.getCamera().getPosition());
            double seamX=SplitAxisFlightQa.PHYSICAL?split.seamX():SplitAxisControls.seamX(split.session());
            V origin=new V(seamX,split.sourceGround(),0);
            if(target!=null){
               Opening side=new Opening(origin,var1.level.dimension()==Level.OVERWORLD?Face.WEST:Face.EAST,144,112);
               Preview address=new Preview(BlockPos.ZERO,true,false,seamX,split.targetGround(),0,List.of());
               deferred=new DeferredAperture(var0,var1.level,target,side,eye,origin,address,split,split.targetGround(),List.of());
            }
            return;
         }
         // Open previews are issued by the server only after an authorized break.
         if (LEGACY_COVER && recent != null && targetWorld(var1, recent) && System.nanoTime() - lastOpen < 1200000000L) {
            long var2 = System.nanoTime();
            if (firstArrival == 0L) {
               firstArrival = var2;
            }

            if (var2 - firstArrival < 165000000L || var1.screen instanceof ReceivingLevelScreen) {
               drawWorldMesh(recent, NativeCloud.vec(var0.getCamera().getPosition()), targetBase(recent));
               lastTargetDraw = var2;
               return;
            }
         }

         if (current != null && !targetWorld(var1, current)) {
            BlockPos var23 = current.pane();
            V var3 = new V((double)var23.getX() + 0.5, (double)var23.getY() + 0.124, (double)var23.getZ() + 0.5);
            V var4 = NativeCloud.vec(var0.getCamera().getPosition());
            V var5 = var3.sub(var4);
            if(ROTATING_QA&&!current.upward()&&ApertureWidthQa.SIDE>=40){
               drawRotatingAperture(var0,var1,current,var3,var4);
               return;
            }
            V distanceOrigin=var5;
            if(ApertureWidthQa.SIDE>=40&&Boolean.getBoolean("nativecloud.portalShowcaseCameraQa")&&
               var0.getCamera().isDetached()&&var0.getCamera().getEntity()==var1.player&&
               var0.getCamera().getPosition().distanceToSqr(var1.player.getEyePosition())<=26*26){
               distanceOrigin=var3.sub(NativeCloud.vec(var1.player.getEyePosition()));
            }
            if (!(ApertureWidthQa.viewDistanceSquared(distanceOrigin.x(),distanceOrigin.y(),distanceOrigin.z()) > 256.0)) {
               double var6 = current.upward() ? -1.0 : 1.0;
               V var8 = targetBase(current).sub(new V(current.targetX(), current.targetY(), current.targetZ())).add(var3);
               if ((var4.y() - var3.y()) * var6 <= 0.0) {
                  if (Math.abs(var4.y() - var3.y()) < 0.85 && Math.abs(var4.x() - var3.x()) < ApertureWidthQa.HALF+.03 && Math.abs(var4.z() - var3.z()) < ApertureWidthQa.HALF+.03) {
                     drawWorldMesh(current, var4, var8);
                  }
               } else {
                  Opening var9 = new Opening(var3, current.upward() ? Face.DOWN : Face.UP, ApertureWidthQa.SIDE, ApertureWidthQa.SIDE);
                  Vec3 var10 = var1.player.getLookAngle();
                  if (!(var5.dot(new V(var10.x, var10.y, var10.z)) < 0.0)) {
                     DetachedDestination var11 = SceneClient.preparedFor(current);
                     if(useDeferredShader()){
                        if(var11!=null)deferred=new DeferredAperture(var0,var1.level,var11,var9,var4,var3,current,null,
                           current.upward()?127.125:Math.ceil(current.targetY())+.125,List.of());
                        // No pre-composite solid pane and no second draw in the same frame.
                        return;
                     }
                     if (var11 == null || !drawRealAperture(var0, var1, var11, var9, var4, var3, current)) {
                        VertexConsumer var12 = BUFFERS.getBuffer(MATERIAL);
                        quad(
                           var12,
                           List.of(var9.from(-ApertureWidthQa.HALF, -ApertureWidthQa.HALF, 0.0), var9.from(ApertureWidthQa.HALF, -ApertureWidthQa.HALF, 0.0), var9.from(ApertureWidthQa.HALF, ApertureWidthQa.HALF, 0.0), var9.from(-ApertureWidthQa.HALF, ApertureWidthQa.HALF, 0.0)),
                           var4,
                           -9397561
                        );
                        BUFFERS.endBatch(MATERIAL);
                        VertexConsumer var13 = BUFFERS.getBuffer(MATERIAL);
                        List var14 = WindowGeometry.planes(var4, var9);

                        for (Cell var16 : current.cells()) {
                           V var17 = var8.add(new V((double)var16.x(), (double)var16.y(), (double)var16.z()));
                           V[] var18 = new V[8];

                           for (int var19 = 0; var19 < 8; var19++) {
                              var18[var19] = var17.add(new V((double)(var19 & 1), (double)(var19 >> 1 & 1), (double)(var19 >> 2 & 1)));
                           }

                           for (int var24 = 0; var24 < 6; var24++) {
                              int[] var20 = FACES[var24];
                              List<V> var21 = WindowGeometry.clipToWindow(List.of(var18[var20[0]], var18[var20[1]], var18[var20[2]], var18[var20[3]]), var14);
                              if (var21.size() > 2) {
                                 List<V> var22 = var21.stream().map(var4x -> {
                                    double var5x = (var3.y() - var4.y()) / (var4x.y() - var4.y());
                                    V var7 = var4.add(var4x.sub(var4).mul(var5x));
                                    return var7.add(new V(0.0, var6 * 0.002 / (1.0 + Math.abs(var4x.y() - var3.y())), 0.0));
                                 }).toList();
                                 quad(var13, var22, var4, shade(var16.color(), SHADE[var24]));
                              }
                           }
                        }

                        BUFFERS.endBatch(MATERIAL);
                     }
                  }
               }
            }
         }
      }
   }

   private static void drawPaired(RenderLevelStageEvent event,Minecraft mc,SplitAxisFlightQa.View view){
      if(view.faceMask()==0)return;
      boolean onNether=mc.level.dimension()==Level.NETHER;
      V source=SplitAxisFlightQa.cubeCenter(view.seamX(),view.sourceGround(),onNether);
      V target=SplitAxisFlightQa.cubeCenter(view.seamX(),view.targetGround(),!onNether);
      V eye=NativeCloud.vec(event.getCamera().getPosition());
      if(source.sub(eye).dot(source.sub(eye))>64*64)return;
      var panes=new ArrayList<Opening>(3);
      for(Face face:Face.values()){
         if((view.faceMask()&PairedFaces.bit(face))==0)continue;
         Opening pane=PairedFaces.opening(source,face);
         if(pane.depth(eye)>1e-5)panes.add(pane);
      }
      if(panes.isEmpty())return;
      var scene=SceneClient.splitDestination(view.session());
      var address=new Preview(BlockPos.ZERO,true,false,target.x(),target.y(),target.z(),List.of());
      if(useDeferredShader()){
         if(scene!=null)deferred=new DeferredAperture(event,mc.level,scene,panes.getFirst(),eye,source,address,view,target.y(),List.copyOf(panes));
         return;
      }
      if(scene==null)return;
      var rendered=new ArrayList<Opening>(panes.size());
      for(var pane:panes){
         var origin=pairedRenderOrigin(source,pane);
         if(drawRealAperture(event,mc,scene,pane,eye,origin,address,null,false,target.y(),List.of(pane))){
            drawPairedCutFace(mc,scene,pane,eye,target.sub(origin));
            rendered.add(pane);
         }
      }
      if(!rendered.isEmpty())drawPairedSpectrum(rendered,eye);
   }

   private static V pairedRenderOrigin(V center,Opening pane){
      // Renderer accepts source-minus-destination; game handoff uses the inverse.
      return center.sub(PairedFaces.translation(center,center,pane.face()));
   }

   /**
    * Minecraft removes faces between two opaque cubes. When a gate cuts through
    * those cubes the cut surface is exposed, even though the saved blocks have
    * not changed. Only emit caps for actual opaque full cubes at the exit.
    * Fluids and partial models must stay in their native render passes.
    */
   private static void drawPairedCutFace(Minecraft mc,DetachedDestination scene,Opening pane,V eye,V toTarget){
      var atlas=net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
      var layer=RenderType.entityCutoutNoCull(atlas);
      var waterLayer=RenderType.entityTranslucent(atlas);
      VertexConsumer out=null;
      var waterCells=new ArrayList<FluidCutCell>(4);
      double half=PairedFaces.HALF;
      var normal=pane.face().n;
      var want=net.minecraft.core.Direction.valueOf(pane.face().name());
      var random=net.minecraft.util.RandomSource.create(0);
      for(double v=-half;v<half;v++)for(double u=-half;u<half;u++){
         var sample=PairedFaces.targetBlockSample(pane,toTarget,u+.5,v+.5);
         var at=BlockPos.containing(sample.x(),sample.y(),sample.z());
         var state=scene.level.getBlockState(at);
         var fluid=state.getFluidState();
         if(!fluid.isEmpty()&&state.getCollisionShape(scene.level,at).isEmpty()){
            var ext=net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid);
            boolean wall=Math.abs(normal.y())<.5;
            double height=fluid.getHeight(scene.level,at);
            if(!wall&&sample.y()>=at.getY()+height)continue;
            if(wall&&height<=0)continue;
            var texture=fluid.isSource()?ext.getStillTexture(fluid,scene.level,at):ext.getFlowingTexture(fluid,scene.level,at);
            if(texture!=null){
               var sprite=mc.getTextureAtlas(atlas).apply(texture);
               int argb=ext.getTintColor(fluid,scene.level,at);
               int light=net.minecraft.client.renderer.LevelRenderer.getLightColor(scene.level,at);
               waterCells.add(new FluidCutCell(u,v,wall?height:1,sprite,argb,light));
            }
            continue;
         }
         if(!state.canOcclude()||!state.isSolidRender(scene.level,at)
             ||!state.isCollisionShapeFullBlock(scene.level,at))continue;
         var model=mc.getBlockRenderer().getBlockModel(state);
         random.setSeed(state.getSeed(at));
         var faces=model.getQuads(state,want,random);
         var baked=faces.isEmpty()?null:faces.getFirst();
         var sprite=baked==null?model.getParticleIcon():baked.getSprite();
         int color=baked!=null&&baked.isTinted()?mc.getBlockColors().getColor(state,scene.level,at,baked.getTintIndex()):0xffffff;
         var local=pane.from(u+.5,v+.5,.01);
         int light=net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,BlockPos.containing(local.x(),local.y(),local.z()));
         if(out==null)out=BUFFERS.getBuffer(layer);
         cutVertex(out,pane.from(u,v,-.001).sub(eye),normal,0xff000000|color,light,sprite.getU0(),sprite.getV1());
         cutVertex(out,pane.from(u+1,v,-.001).sub(eye),normal,0xff000000|color,light,sprite.getU1(),sprite.getV1());
         cutVertex(out,pane.from(u+1,v+1,-.001).sub(eye),normal,0xff000000|color,light,sprite.getU1(),sprite.getV0());
         cutVertex(out,pane.from(u,v+1,-.001).sub(eye),normal,0xff000000|color,light,sprite.getU0(),sprite.getV0());
      }
      if(out!=null)BUFFERS.endBatch(layer);
      if(!waterCells.isEmpty()){
         out=BUFFERS.getBuffer(waterLayer);
         for(var cell:waterCells){
            double u=cell.u(),v=cell.v(),h=cell.height();
            var sprite=cell.sprite();
            float top=sprite.getV1()+(sprite.getV0()-sprite.getV1())*(float)h;
            cutVertex(out,pane.from(u,v,-.001).sub(eye),normal,cell.argb(),cell.light(),sprite.getU0(),sprite.getV1());
            cutVertex(out,pane.from(u+1,v,-.001).sub(eye),normal,cell.argb(),cell.light(),sprite.getU1(),sprite.getV1());
            cutVertex(out,pane.from(u+1,v+h,-.001).sub(eye),normal,cell.argb(),cell.light(),sprite.getU1(),top);
            cutVertex(out,pane.from(u,v+h,-.001).sub(eye),normal,cell.argb(),cell.light(),sprite.getU0(),top);
         }
         BUFFERS.endBatch(waterLayer);
      }
   }

   private record FluidCutCell(double u,double v,double height,net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
                               int argb,int light){}

   private static void cutVertex(VertexConsumer out,V p,V n,int argb,int light,float u,float v){
      out.addVertex((float)p.x(),(float)p.y(),(float)p.z()).setColor(argb)
         .setUv(u,v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
         .setLight(light).setNormal((float)n.x(),(float)n.y(),(float)n.z());
   }

   private static final RenderType FACE_SPECTRUM=RenderType.create(
      "native_cloud_paired_face_spectrum",DefaultVertexFormat.POSITION_COLOR,Mode.TRIANGLES,16384,false,false,
      CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setCullState(RenderStateShard.NO_CULL).setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
         .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

   private static void drawPairedSpectrum(List<Opening> panes,V eye){
      var out=BUFFERS.getBuffer(FACE_SPECTRUM);
      double time=(System.nanoTime()%314_159_265_359L)*1e-9;
      final int n=14;
      // Evaluate each lattice sample once per frame; the GPU interpolates the vertex colors.
      int[][] color=new int[n+1][n+1];
      for(int y=0;y<=n;y++)for(int x=0;x<=n;x++)
         color[y][x]=ApertureSpectrum.sample(2.0*x/n-1,2.0*y/n-1,time);
      for(Opening pane:panes){
         var p=new V[n+1][n+1];
         for(int y=0;y<=n;y++)for(int x=0;x<=n;x++)
            p[y][x]=pane.from((2.0*x/n-1)*PairedFaces.HALF,(2.0*y/n-1)*PairedFaces.HALF,.002);
         for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            V a=p[y][x],b=p[y][x+1],c=p[y+1][x+1],d=p[y+1][x];
            int ca=color[y][x],cb=color[y][x+1],cc=color[y+1][x+1],cd=color[y+1][x];
            vert(out,a,eye,ca);vert(out,b,eye,cb);vert(out,c,eye,cc);
            vert(out,a,eye,ca);vert(out,c,eye,cc);vert(out,d,eye,cd);
         }
      }
      BUFFERS.endBatch(FACE_SPECTRUM);
   }

   private static void drawRotatingAperture(RenderLevelStageEvent event,Minecraft mc,Preview preview,V source,V eye) {
      try{if(net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse())return;}
      catch(LinkageError ignored){}
      if(source.sub(eye).dot(source.sub(eye))>64*64)return;
      var dst=new RotatingSeam.Vec(preview.targetX(),Math.ceil(preview.targetY())+.125,preview.targetZ());
      var scene=SceneClient.preparedFor(preview);
      var target=mc.getMainRenderTarget();
      if(scene==null||!scene.modelReady()||!target.isStencilEnabled()||
         GL11.glGetInteger(36006)!=target.frameBufferId||GL11.glIsEnabled(2960))return;
      if(rotatingStart<0)rotatingStart=mc.level.getGameTime();
      long elapsed=Math.max(0,mc.level.getGameTime()-rotatingStart);
      var motion=new RotatingSeam.Motion(new RotatingSeam.Vec(source.x(),source.y(),source.z()),
         dst,new RotatingSeam.Vec(0,0,0),320,ApertureWidthQa.SIDE,ApertureWidthQa.SIDE);
      var frame=motion.at(elapsed,event.getPartialTick().getGameTimeDeltaPartialTick(false));
      var projection=RotatingSeamProjection.clipped(event.getProjectionMatrix(),event.getModelViewMatrix(),
         frame,new RotatingSeam.Vec(eye.x(),eye.y(),eye.z()));
      if(projection==null)return;
      GL11.glEnable(2960);
      try{
         GL11.glStencilMask(128);
         GL11.glClearStencil(0);
         GL11.glClear(1024);
         GL11.glStencilFunc(519,128,128);
         GL11.glStencilOp(7680,7680,7681);
         var stencil=BUFFERS.getBuffer(STENCIL_MASK);
         quad(stencil,List.of(seamCorner(frame,-1,-1),seamCorner(frame,1,-1),
            seamCorner(frame,1,1),seamCorner(frame,-1,1)),eye,-1);
         BUFFERS.endBatch(STENCIL_MASK);
         GL11.glStencilMask(0);
         GL11.glStencilFunc(514,128,128);
         GL11.glStencilOp(7680,7680,7680);
         int meshes=scene.drawRotatingTerrain(event,source.x()-dst.x(),source.y()-dst.y(),source.z()-dst.z(),projection);
         int quarter=(int)(elapsed/80);
         if(meshes>0&&quarter!=rotatingQuarter){
            rotatingQuarter=quarter;
            org.slf4j.LoggerFactory.getLogger("rotating_portal_qa").info(
               "ROTATING_SEAM_FRAME quarter={} intoTarget={} nativeLayers={} shaderPack=false",quarter,frame.intoTarget(),meshes);
         }
      }finally{
         GL11.glStencilMask(128);
         GL11.glClearStencil(0);
         GL11.glClear(1024);
         GL11.glStencilMask(255);
         GL11.glStencilFunc(519,0,255);
         GL11.glStencilOp(7680,7680,7680);
         GL11.glDisable(2960);
      }
   }

   private static V seamCorner(RotatingSeam.Frame frame,double u,double v){
      var p=frame.corner(u,v);
      return new V(p.x(),p.y(),p.z());
   }

   private static boolean drawRealAperture(RenderLevelStageEvent var0, Minecraft var1, DetachedDestination var2, Opening var3, V var4, V var5, Preview var6) {
      return drawRealAperture(var0,var1,var2,var3,var4,var5,var6,null,false);
   }
   private static boolean drawRealAperture(RenderLevelStageEvent var0, Minecraft var1, DetachedDestination var2, Opening var3, V var4, V var5, Preview var6, RenderTarget nativeView,boolean invertMask) {
      return drawRealAperture(var0,var1,var2,var3,var4,var5,var6,nativeView,invertMask,
         var6.upward()?127.125:Math.ceil(var6.targetY())+.125,List.of());
   }
   private static boolean drawRealAperture(RenderLevelStageEvent var0, Minecraft var1, DetachedDestination var2, Opening var3, V var4, V var5, Preview var6, RenderTarget nativeView,boolean invertMask,double destY,List<Opening> paired) {
      return drawRealAperture(var0,var1,var2,var3,var4,var5,var6,nativeView,invertMask,destY,paired,false);
   }

   private static boolean drawRealAperture(RenderLevelStageEvent var0, Minecraft var1, DetachedDestination var2, Opening var3, V var4, V var5, Preview var6, RenderTarget nativeView,boolean invertMask,double destY,List<Opening> paired,boolean maskCaptured) {
      RenderTarget var7 = var1.getMainRenderTarget();
      int drawFramebuffer=GL11.glGetInteger(36006);
      boolean shader=false;
      if(SHADER_APERTURE){
         try{shader=net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse();}
         catch(LinkageError ignored){}
      }
      boolean legacy=var7.isStencilEnabled()&&drawFramebuffer==var7.frameBufferId;
      if(shader){
         // Inspect the attachment of the actual draw FBO, not the legacy
         // context-wide stencil query (which can disagree with the bound FBO).
         int stencilObject=drawFramebuffer==0?GL11.GL_NONE:
            org.lwjgl.opengl.GL30.glGetFramebufferAttachmentParameteri(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,
               org.lwjgl.opengl.GL30.GL_STENCIL_ATTACHMENT,org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
         int stencilBits=stencilObject==GL11.GL_NONE?0:
            org.lwjgl.opengl.GL30.glGetFramebufferAttachmentParameteri(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,
               org.lwjgl.opengl.GL30.GL_STENCIL_ATTACHMENT,org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE);
         if(drawFramebuffer!=lastShaderFramebuffer||stencilBits!=lastShaderStencilBits){
            lastShaderFramebuffer=drawFramebuffer;lastShaderStencilBits=stencilBits;
            SHADER_LOG.info("PORTAL_SHADER_APERTURE drawFramebuffer={} main={} stencilObject={} stencilBits={} existingStencil={} prebuiltScene={}",
               drawFramebuffer,var7.frameBufferId,stencilObject,stencilBits,GL11.glIsEnabled(2960),var2.modelReady());
         }
         // The active Iris draw target is often not Minecraft.mainRenderTarget.
         // Only use the existing stencil attachment; never replace Iris's depth buffer.
         legacy=drawFramebuffer!=0&&stencilBits>=8;
      }
      if (legacy && !GL11.glIsEnabled(2960)) {
         GL11.glEnable(2960);

         boolean var11;
         try {
            if(!maskCaptured)stampAperture(var3,var4,paired);
            GL11.glStencilMask(0);
            GL11.glStencilFunc(invertMask ? GL11.GL_NOTEQUAL : GL11.GL_EQUAL,128,128);
            GL11.glStencilOp(7680, 7680, 7680);
            double var9 = destY;
            if(nativeView!=null){
               nativeView.blitToScreen(var7.viewWidth,var7.viewHeight,false);
               RenderSystem.enableDepthTest();
            }else if(shader){
               int submitted=useDeferredShader()
                 ?var2.drawAfterSourceComposite(var0,var5.x()-var6.targetX(),var5.y()-var9,var5.z()-var6.targetZ())
                 :var2.drawSubmittedLayers(var0,var5.x()-var6.targetX(),var5.y()-var9,var5.z()-var6.targetZ());
               if(submitted>0&&!shaderTerrainReported){
                  SHADER_LOG.info("PORTAL_SHADER_APERTURE submitted {} real destination land layers to the bound framebuffer",submitted);
                  shaderTerrainReported=true;
               }
            }else var2.draw(var0, var5.x() - var6.targetX(), var5.y() - var9, var5.z() - var6.targetZ());
            if(nativeView==null||paired.isEmpty())var2.drawRemoteClouds(var0,var5.x()-var6.targetX(),var5.y()-var9,var5.z()-var6.targetZ());
            var11 = true;
         } finally {
            GL11.glStencilMask(128);
            GL11.glClearStencil(0);
            GL11.glClear(1024);
            resetPortalStencilState();
         }

         return var11;
      } else {
         return false;
      }
   }

   private static boolean targetWorld(Minecraft var0, Preview var1) {
      return var0.level != null && (var1.upward() ? var0.level.dimension().location().equals(HEAVEN) : var0.level.dimension() == Level.OVERWORLD);
   }

   private static V targetBase(Preview var0) {
      return new V(Math.floor(var0.targetX()), Math.floor(var0.targetY()), Math.floor(var0.targetZ()));
   }

   private static void drawWorldMesh(Preview var0, V var1, V var2) {
      VertexConsumer var3 = BUFFERS.getBuffer(MATERIAL);

      for (Cell var5 : var0.cells()) {
         V var6 = var2.add(new V((double)var5.x(), (double)var5.y(), (double)var5.z()));
         V[] var7 = new V[8];

         for (int var8 = 0; var8 < 8; var8++) {
            var7[var8] = var6.add(new V((double)(var8 & 1), (double)(var8 >> 1 & 1), (double)(var8 >> 2 & 1)));
         }

         for (int var10 = 0; var10 < 6; var10++) {
            int[] var9 = FACES[var10];
            quad(var3, List.of(var7[var9[0]], var7[var9[1]], var7[var9[2]], var7[var9[3]]), var1, shade(var5.color(), SHADE[var10]));
         }
      }

      BUFFERS.endBatch(MATERIAL);
   }

   private static void drawReceivingScene(GuiGraphics var0, Minecraft var1) {
      int var2 = var0.guiWidth();
      int var3 = var0.guiHeight();
      var0.fill(0, 0, var2, var3, -6307348);
      Camera var4 = var1.gameRenderer.getMainCamera();
      V var5 = NativeCloud.vec(var4.getPosition());
      if (Math.abs(var5.y() - recent.targetY()) > 8.0) {
         var5 = NativeCloud.vec(var1.player.getEyePosition());
      }

      V var6 = NativeCloud.vec(var1.player.getViewVector(1.0F));
      V var7 = var6.cross(new V(0.0, 1.0, 0.0));
      double var8 = Math.sqrt(var7.dot(var7));
      if (!(var8 < 1.0E-5)) {
         V var10 = var7.mul(1.0 / var8);
         V var11 = var10.cross(var6);
         double var12 = (double)var3 / (2.0 * Math.tan(Math.toRadians((double)((Integer)var1.options.fov().get()).intValue()) / 2.0));
         ArrayList<PreviewClient.ScreenFace> var14 = new ArrayList();

         for (Cell var16 : recent.cells()) {
            V var17 = targetBase(recent).add(new V((double)var16.x(), (double)var16.y(), (double)var16.z()));
            V[] var18 = new V[8];

            for (int var19 = 0; var19 < 8; var19++) {
               var18[var19] = var17.add(new V((double)(var19 & 1), (double)(var19 >> 1 & 1), (double)(var19 >> 2 & 1)));
            }

            for (int var36 = 0; var36 < 6; var36++) {
               float[] var20 = new float[4];
               float[] var21 = new float[4];
               double var22 = 0.0;
               boolean var24 = true;

               for (int var25 = 0; var25 < 4; var25++) {
                  V var26 = var18[FACES[var36][var25]].sub(var5);
                  double var27 = var26.dot(var6);
                  if (var27 < 0.08) {
                     var24 = false;
                     break;
                  }

                  var20[var25] = (float)((double)var2 * 0.5 + var26.dot(var10) * var12 / var27);
                  var21[var25] = (float)((double)var3 * 0.5 - var26.dot(var11) * var12 / var27);
                  var22 += var27;
               }

               if (var24) {
                  var14.add(new PreviewClient.ScreenFace(var20, var21, var22 * 0.25, shade(var16.color(), SHADE[var36])));
               }
            }
         }

         var14.sort(Comparator.comparingDouble(PreviewClient.ScreenFace::depth).reversed());
         Matrix4f var32 = var0.pose().last().pose();
         Tesselator var33 = Tesselator.getInstance();
         if (!var14.isEmpty()) {
            BufferBuilder var34 = var33.begin(Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            for (PreviewClient.ScreenFace var37 : var14) {
               for (int var23 : new int[]{0, 1, 2, 0, 2, 3}) {
                  var34.addVertex(var32, var37.x()[var23], var37.y()[var23], 1.0F).setColor(var37.color());
               }
            }

            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();

            try {
               BufferUploader.drawWithShader(var34.buildOrThrow());
            } finally {
               RenderSystem.enableDepthTest();
               RenderSystem.enableCull();
            }
         }
      }
   }

   private static int shade(int var0, float var1) {
      return 0xFF000000 | (int)((float)(var0 >>> 16 & 0xFF) * var1) << 16 | (int)((float)(var0 >>> 8 & 0xFF) * var1) << 8 | (int)((float)(var0 & 0xFF) * var1);
   }

   private static void quad(VertexConsumer var0, List<V> var1, V var2, int var3) {
      if (var1.size() >= 3) {
         for (int var4 = 1; var4 < var1.size() - 1; var4++) {
            vert(var0, (V)var1.getFirst(), var2, var3);
            vert(var0, (V)var1.get(var4), var2, var3);
            vert(var0, (V)var1.get(var4 + 1), var2, var3);
         }
      }
   }

   private static void vert(VertexConsumer var0, V var1, V var2, int var3) {
      V var4 = var1.sub(var2);
      var0.addVertex((float)var4.x(), (float)var4.y(), (float)var4.z()).setColor(var3);
   }

   private static record ScreenFace(float[] x, float[] y, double depth, int color) {
   }
}
