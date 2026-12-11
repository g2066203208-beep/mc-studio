package dev.cloudwindow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/** Experimental independent Iris terrain pass. Never replaces the active game's world or renderer permanently. */
public final class PortalDestinationIris {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.portalDestinationIrisQa");
    private static final boolean NATIVE_WORLD=Boolean.getBoolean("nativecloud.portalNativeWorldRendererQa");
    private static final boolean NATIVE_GAME=Boolean.getBoolean("nativecloud.portalNativeGameRendererQa");
    private static final boolean TARGET_DIAGNOSTICS=Boolean.getBoolean("nativecloud.portalNativeVisibilityQa");
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("portal_destination_iris");
    private static final boolean PAIRED_CLIP=Boolean.getBoolean("nativecloud.portalPairedClipQa");
    private static WindowGeometry.Opening pairedExit;
    private static TextureTarget image;
    private static net.minecraft.client.renderer.LevelRenderer worldRenderer;
    private static net.minecraft.client.renderer.LightTexture worldLight;
    private static RenderTarget targetOverride;
    private static net.minecraft.client.Camera cameraOverride;
    private static IrisRenderingPipeline active;
    private static IrisRenderingPipeline destinationPipeline;
    private static ShaderPack pack;
    private static ClientLevel boundWorld;
    private static final boolean ADOPT_WARM=Boolean.getBoolean("nativecloud.portalAdoptWarmIrisQa");
    private static final boolean RETAIN_OUTGOING=Boolean.getBoolean("nativecloud.portalRetainOutgoingIrisQa");
    private static ClientLevel armedAdoption, armedSource;
    private record ParkedPipeline(NamespacedId dimension,ShaderPack pack,IrisRenderingPipeline pipeline,Settings settings) {}
    private static ParkedPipeline parked;
    private static Settings destinationSettings;
    private record Settings(
        it.unimi.dsi.fastutil.objects.Object2IntMap<net.minecraft.world.level.block.state.BlockState> blocks,
        java.util.Map<net.minecraft.world.level.block.Block,net.irisshaders.iris.shaderpack.materialmap.BlockRenderType> types,
        it.unimi.dsi.fastutil.objects.Object2IntFunction<NamespacedId> entities,
        it.unimi.dsi.fastutil.objects.Object2IntFunction<NamespacedId> items,
        net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType format,
        float ao,boolean separateAo,boolean directional,boolean voxelize,boolean separateDraws) {
        static Settings read(net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings w) {
            return new Settings(w.getBlockStateIds(),w.getBlockTypeIds(),w.getEntityIds(),w.getItemIds(),
                w.getVertexFormat(),w.getAmbientOcclusionLevel(),w.shouldUseSeparateAo(),w.shouldDisableDirectionalShading(),
                w.shouldVoxelizeLightBlocks(),w.shouldSeparateEntityDraws());
        }
        void apply(net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings w) {
            w.setBlockStateIds(blocks);w.setBlockTypeIds(types);w.setEntityIds(entities);w.setItemIds(items);w.setVertexFormat(format);
            w.setAmbientOcclusionLevel(ao);w.setUseSeparateAo(separateAo);w.setDisableDirectionalShading(directional);
            w.setVoxelizeLightBlocks(voxelize);w.setSeparateEntityDraws(separateDraws);
        }
    }

    static void armAdoption(ClientLevel source,ClientLevel level) {
        if(ADOPT_WARM){armedSource=source;armedAdoption=level;}
    }
    static void clearAdoption() { armedAdoption=null;armedSource=null; }

    /** Keep only the exact outgoing shader programs at an authorized paired handoff.
     * The map remains Iris-owned; its normal destruction handles all other entries. */
    public static void parkOutgoingPipeline(Object manager,java.util.Map<Object,Object> entries){
        if(!RETAIN_OUTGOING||armedSource==null||armedAdoption==null||inDestinationPass()
            ||Minecraft.getInstance().level!=armedAdoption||manager!=Iris.getPipelineManager()
            ||!"1.8.14-beta.1".equals(Iris.getVersion().split("\\+",2)[0]))return;
        var currentPack=Iris.getCurrentPack().orElse(null);
        if(currentPack==null||currentPack!=pack||destinationPipeline==null||
             !"ComplementaryReimagined_r5.10.zip".equals(Iris.getCurrentPackName()))return;
        var key=new NamespacedId(armedSource.dimension().location().toString());
        var value=entries.get(key);
        if(!(value instanceof IrisRenderingPipeline pipeline)||pipeline!=Iris.getPipelineManager().getPipelineNullable()
            ||pipeline==destinationPipeline)return;
        releaseParked();
        if(!entries.remove(key,pipeline))return;
        parked=new ParkedPipeline(key,currentPack,pipeline,Settings.read(
            net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE));
        LOG.info("PORTAL_IRIS_PARK saved {} pipeline={}",key,System.identityHashCode(pipeline));
    }

    public static void releaseParked(){
        var previous=parked;
        parked=null;
        if(previous!=null)previous.pipeline().destroy();
    }

    private static ParkedPipeline claimParked(NamespacedId dimension,ShaderPack currentPack){
        var previous=parked;
        if(previous==null)return null;
        if(previous.pack()!=currentPack){releaseParked();return null;}
        if(!previous.dimension().equals(dimension))return null;
        parked=null;
        try{
            // This is a new framebuffer attachment, not the old dimension's history.
            clearPipelineHistory(previous.pipeline(),"renderTargets");
            clearPipelineHistory(previous.pipeline(),"shadowRenderTargets");
            return previous;
        }catch(ReflectiveOperationException|RuntimeException ex){
            previous.pipeline().destroy();
            LOG.warn("PORTAL_IRIS_PARK could not rebind retained pipeline",ex);
            return null;
        }
    }

    /** Transfer ownership only at the real authorized switch, never at a normal shader reload. */
    public static WorldRenderingPipeline takeWarmPipeline(NamespacedId dimension) {
        var level=armedAdoption;
        if(!ADOPT_WARM||level==null||level!=Minecraft.getInstance().level||
            !dimension.toString().equals(level.dimension().location().toString())||
            !nativeTerrainProven(level)||inDestinationPass()||destinationPipeline==null||destinationSettings==null||
            pack!=Iris.getCurrentPack().orElse(null)||
            !"1.8.14-beta.1".equals(Iris.getVersion().split("\\+",2)[0]))return null;
        var transfer=destinationPipeline;
        // Iris updates the color and depth attachments against the live main target in begin/finalize.
        // Different targets must not carry the off-screen temporal and shadow history forward.
        try {
            clearPipelineHistory(transfer,"renderTargets");
            clearPipelineHistory(transfer,"shadowRenderTargets");
        }catch(ReflectiveOperationException|RuntimeException ex){
            LOG.warn("PORTAL_WARM_IRIS declined: cannot clear portal history",ex);
            return null;
        }
        var settings=net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE;
        destinationSettings.apply(settings);
        net.irisshaders.iris.uniforms.SystemTimeUniforms.COUNTER.reset();
        net.irisshaders.iris.uniforms.SystemTimeUniforms.TIMER.reset();
        destinationPipeline=null;
        armedAdoption=null;
        LOG.info("PORTAL_WARM_IRIS adopted destination={} epoch={} pipeline={} target={}",
            dimension,pipelineEpoch,System.identityHashCode(transfer),Minecraft.getInstance().getMainRenderTarget().frameBufferId);
        return transfer;
    }
    private static void clearPipelineHistory(IrisRenderingPipeline pipeline,String field) throws ReflectiveOperationException {
        var slot=IrisRenderingPipeline.class.getDeclaredField(field);
        if(!slot.trySetAccessible())throw new IllegalAccessException(field);
        var targets=slot.get(pipeline);
        if(targets==null)return;
        var needs=targets.getClass().getDeclaredField("fullClearRequired");
        if(!needs.trySetAccessible())throw new IllegalAccessException("fullClearRequired");
        needs.setBoolean(targets,true);
    }

    private static boolean outputLogged, failed;
    private static long pipelineEpoch;
    private static long lastVisibilitySample;
    private static final String CAPTURE_DIR=System.getProperty("nativecloud.portalTargetBufferCapture");
    private static boolean capturedBefore,capturedAfter;
    private static final boolean DRAW_PROOF=Boolean.getBoolean("nativecloud.portalNativeDrawProofQa");
    private static final boolean TARGET_DEPTH_SEED=Boolean.getBoolean("nativecloud.portalDepthSeedQa");
    private static boolean seededDepth,reportedDepthSeed;

    private static int drawQuery,proofCount,proofFbo,proofColor,proofProgram;
    private static boolean destinationTerrainProven;
    private static boolean queryOpen;
    private static String proofPhase;

    public static void beforeNativeTerrainBatch(int batchSize){
        if(active==null||batchSize<=0)return;
        // Shadow depth has a separate framebuffer; witness only the color terrain.
        if(net.irisshaders.iris.shadows.ShadowRenderer.ACTIVE)return;
        if(TARGET_DEPTH_SEED&&!seededDepth){
            seededDepth=true;
            com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
            com.mojang.blaze3d.systems.RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
            org.lwjgl.opengl.GL11.glClearDepth(1);
            org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
            if(!reportedDepthSeed){
                LOG.info("PORTAL_NATIVE_DEPTH_SEED cleared the target terrain depth only before its first draw");
                reportedDepthSeed=true;
            }
        }
        if(!DRAW_PROOF||proofCount>=8||queryOpen)return;
        if(drawQuery!=0){
            if(org.lwjgl.opengl.GL15.glGetQueryObjecti(drawQuery,org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE)==0)return;
            int samples=org.lwjgl.opengl.GL15.glGetQueryObjectui(drawQuery,org.lwjgl.opengl.GL15.GL_QUERY_RESULT);
            if(samples>0&&proofColor!=0)destinationTerrainProven=true;
            LOG.info("PORTAL_NATIVE_DRAW_PROOF phase={} framebuffer={} color0={} program={} samples={}",
                proofPhase,proofFbo,proofColor,proofProgram,samples);
            org.lwjgl.opengl.GL15.glDeleteQueries(drawQuery);
            drawQuery=0;
            if(++proofCount>=8)return;
        }
        int kind=org.lwjgl.opengl.GL15.GL_SAMPLES_PASSED;
        if(org.lwjgl.opengl.GL15.glGetQueryi(kind,org.lwjgl.opengl.GL15.GL_CURRENT_QUERY)!=0)return;
        int binding=org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING;
        int framebuffer=org.lwjgl.opengl.GL11.glGetInteger(binding);
        if(framebuffer==0)return;
        int target=org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER;
        int attachment=org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0;
        int type=org.lwjgl.opengl.GL30.glGetFramebufferAttachmentParameteri(target,attachment,
            org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        proofColor=type==0?0:org.lwjgl.opengl.GL30.glGetFramebufferAttachmentParameteri(target,attachment,
            org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        proofFbo=framebuffer;
        proofProgram=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
        proofPhase=String.valueOf(active.getPhase());
        drawQuery=org.lwjgl.opengl.GL15.glGenQueries();
        org.lwjgl.opengl.GL15.glBeginQuery(kind,drawQuery);
        queryOpen=true;
    }

    public static void afterNativeTerrainBatch(){
        if(!queryOpen)return;
        org.lwjgl.opengl.GL15.glEndQuery(org.lwjgl.opengl.GL15.GL_SAMPLES_PASSED);
        queryOpen=false;
    }

    public static String veilFingerprint(){
        return active==null||!NATIVE_WORLD?null:"realwalkers-destination-"+pipelineEpoch;
    }
    private PortalDestinationIris(){}

    public static boolean requested(){return ENABLED;}
    public static net.minecraft.client.Camera cameraOverride(){return cameraOverride;}
    public static RenderTarget targetOverride(){return targetOverride;}
    public static WorldRenderingPipeline pipelineOverride(){return active;}
    public static boolean inDestinationPass(){return targetOverride!=null;}

    public static void discard(){
        if(inDestinationPass())return;
        if(worldRenderer!=null){worldRenderer.close();worldRenderer=null;}
        if(worldLight!=null){worldLight.close();worldLight=null;}
        if(destinationPipeline!=null)destinationPipeline.destroy();
        if(image!=null)image.destroyBuffers();
        destinationPipeline=null;
        destinationSettings=null;
        image=null;
        boundWorld=null;
        pack=null;
        failed=false;
        outputLogged=false;
        lastVisibilitySample=0;
        capturedBefore=false;capturedAfter=false;
        if(drawQuery!=0){org.lwjgl.opengl.GL15.glDeleteQueries(drawQuery);drawQuery=0;}
        proofCount=0;
        destinationTerrainProven=false;
    }

    /** Only valid for the scene whose own native pass finished with real terrain samples. */
    static boolean nativeTerrainProven(net.minecraft.client.multiplayer.ClientLevel level){
        return level!=null&&boundWorld==level&&destinationTerrainProven&&outputLogged&&!failed;
    }

    static net.minecraft.client.renderer.LevelRenderer takeDrawnRenderer(ClientLevel level){
        if(inDestinationPass()||!nativeTerrainProven(level)||worldRenderer==null||
           worldRenderer==Minecraft.getInstance().levelRenderer||worldRenderer.countRenderedSections()==0)return null;
        var drawn=worldRenderer;
        worldRenderer=null; // SceneClient transfers sole ownership to the native gameplay renderer.
        return drawn;
    }

    static void invalidateSection(ClientLevel level,net.minecraft.core.SectionPos s){
        if(level==boundWorld&&worldRenderer!=null)worldRenderer.setSectionDirtyWithNeighbors(s.x(),s.y(),s.z());
    }

    /** Called only during the nested native GameRenderer draw, with the real target camera set. */
    public static Matrix4f pairedProjection(Matrix4f original){
        if(!PAIRED_CLIP||pairedExit==null||cameraOverride==null||!inDestinationPass())return original;
        var modelView=new Matrix4f().rotation(cameraOverride.rotation().conjugate(new org.joml.Quaternionf()));
        var projected=RotatingSeamProjection.paired(original,modelView,pairedExit,NativeCloud.vec(cameraOverride.getPosition()));
        return projected==null?original:projected;
    }

    static RenderTarget render(RenderLevelStageEvent event,DetachedDestination destination,double dx,double dy,double dz){
        return render(event,destination,dx,dy,dz,null);
    }

    static RenderTarget render(RenderLevelStageEvent event,DetachedDestination destination,double dx,double dy,double dz,WindowGeometry.Opening exit){
        if(!ENABLED||inDestinationPass()||failed||!destination.previewReady())return null;
        var mc=Minecraft.getInstance();
        var source=mc.level;
        if(source==null||source==destination.level)return null;
        var sky=destination.sky();
        var activePack=Iris.getCurrentPack().orElse(null);
        if(sky==null||activePack==null||!"ComplementaryReimagined_r5.10.zip".equals(Iris.getCurrentPackName()))return null;
        var sourceTarget=mc.getMainRenderTarget();
        int sourceDepthFunc=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_DEPTH_FUNC);
        boolean sourceDepthMask=org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        seededDepth=false;
        var sourceRenderer=mc.levelRenderer;
        var sourceHit=mc.hitResult;
        var sourceCamera=event.getCamera();
        boolean sourceCull=mc.smartCull;
        var viewAccess=mc instanceof PortalCommitClientAccess access?access:null;
        if(NATIVE_WORLD&&viewAccess==null)return null;
        var game=(Object)mc.gameRenderer instanceof PortalGameRendererAccess access?access:null;
        if(NATIVE_GAME&&game==null)return null;
        var gameCamera=NATIVE_GAME?game.realwalkers$portalCameraField():null;
        var gameLight=NATIVE_GAME?game.realwalkers$portalLightField():null;
        boolean gameHand=NATIVE_GAME&&game.realwalkers$portalHandFlag();
        var sourceShader=Iris.getPipelineManager().getPipelineNullable();
        var uniforms=net.irisshaders.iris.uniforms.CapturedRenderingState.INSTANCE;
        var oldModel=new Matrix4f(uniforms.getGbufferModelView());
        var oldProjection=new Matrix4f(uniforms.getGbufferProjection());
        var oldFog=new org.joml.Vector3d(uniforms.getFogColor());
        var meshMatrices=event.getProjectionMatrix();
        var ws=net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE;
        var oldBlocks=ws.getBlockStateIds(); var oldTypes=ws.getBlockTypeIds();
        var oldEntities=ws.getEntityIds(); var oldItems=ws.getItemIds(); var oldFormat=ws.getVertexFormat();
        var oldAo=ws.getAmbientOcclusionLevel(); var oldSeparateAo=ws.shouldUseSeparateAo();
        var oldDirectional=ws.shouldDisableDirectionalShading(); var oldVoxelize=ws.shouldVoxelizeLightBlocks();
        var oldEntityDraws=ws.shouldSeparateEntityDraws(); var oldReload=ws.isReloadRequired();
        try {
            if(image==null||boundWorld!=destination.level||pack!=activePack
                    ||image.viewWidth!=sourceTarget.viewWidth||image.viewHeight!=sourceTarget.viewHeight){
                discard();
                image=new TextureTarget(sourceTarget.viewWidth,sourceTarget.viewHeight,true,Minecraft.ON_OSX);
                boundWorld=destination.level;
                pack=activePack;
            }
            targetOverride=image;
            mc.level=destination.level;
            destination.level.setGameTime(sky.tick());
            destination.level.setDayTime(sky.daylight());
            destination.level.setRainLevel(sky.rain());
            destination.level.setThunderLevel(sky.thunder());
            cameraOverride=new DestinationCamera(event.getCamera(),destination.level,dx,dy,dz);
            pairedExit=exit;
            if(destinationPipeline==null){
                var dimension=new NamespacedId(boundWorld.dimension().location().toString());
                var saved=claimParked(dimension,pack);
                if(saved==null){
                    destinationPipeline=new IrisRenderingPipeline(pack.getProgramSet(dimension));
                    if(ADOPT_WARM)destinationSettings=Settings.read(ws);
                }else{
                    destinationPipeline=saved.pipeline();
                    destinationSettings=saved.settings();
                    LOG.info("PORTAL_IRIS_PARK reused {} pipeline={} for reverse view",dimension,System.identityHashCode(destinationPipeline));
                }
                if(destinationPipeline==sourceShader)throw new IllegalStateException("source Iris pipeline alias");
                pipelineEpoch++;
                LOG.info("PORTAL_DESTINATION_IRIS created framebuffer={} destination={} source={}",
                    image.frameBufferId,boundWorld.dimension().location(),source.dimension().location());
            }
            if(destinationSettings!=null)destinationSettings.apply(ws);
            active=destinationPipeline;
            image.setClearColor(0.45f,0.55f,0.72f,1f);
            image.clear(Minecraft.ON_OSX);
            image.bindWrite(true);
            uniforms.setGbufferModelView(event.getModelViewMatrix());
            uniforms.setGbufferProjection(meshMatrices);
            if(NATIVE_WORLD){
                if(worldRenderer==null){
                    destination.registerSodiumDestinationChunks();
                    worldRenderer=new net.minecraft.client.renderer.LevelRenderer(mc,mc.getEntityRenderDispatcher(),
                        mc.getBlockEntityRenderDispatcher(),new net.minecraft.client.renderer.RenderBuffers(1));
                    worldLight=new net.minecraft.client.renderer.LightTexture(mc.gameRenderer,mc);
                    viewAccess.realwalkers$swapPortalViewRenderer(worldRenderer);
                    worldRenderer.setLevel(boundWorld);
                    worldRenderer.onResourceManagerReload(mc.getResourceManager());
                }else viewAccess.realwalkers$swapPortalViewRenderer(worldRenderer);
                mc.hitResult=null;
                // A through-portal camera is not inside the source occlusion graph.
                // Keep the ordinary renderer's setting untouched outside this pass.
                if(TARGET_DIAGNOSTICS)mc.smartCull=false;
                worldLight.tick();
                worldLight.updateLightTexture(1f);
                if(NATIVE_GAME){
                    game.realwalkers$bindPortalRenderFields(cameraOverride,worldLight,false);
                    mc.getProfiler().push("realwalkers_target_game_renderer");
                    try{
                        mc.gameRenderer.renderLevel(mc.getTimer());
                    }finally{
                        mc.getProfiler().pop();
                    }
                }else{
                    worldRenderer.prepareCullFrustum(cameraOverride.getPosition(),event.getModelViewMatrix(),meshMatrices);
                    worldRenderer.renderLevel(mc.getTimer(),false,cameraOverride,mc.gameRenderer,worldLight,
                        event.getModelViewMatrix(),meshMatrices);
                }
                if(TARGET_DIAGNOSTICS)sampleNativeVisibility(cameraOverride);
                if(capturedBefore&&!capturedAfter){
                    capturedAfter=true;
                    dumpColor("target-composite.png",image.getColorTextureId(),image.viewWidth,image.viewHeight);
                }
                if(!outputLogged){
                    LOG.info("PORTAL_DESTINATION_NATIVE finalized target renderer dimension={} daylight={}; active gameplay level restored on exit",
                        boundWorld.dimension().location(),sky.daylight());
                    outputLogged=true;
                }
            }else{
                destinationPipeline.beginLevelRendering();
                int draws;
                try{
                    draws=destination.drawIrisPhase(event,dx,dy,dz,destinationPipeline,false);
                    destinationPipeline.beginTranslucents();
                    draws+=destination.drawIrisPhase(event,dx,dy,dz,destinationPipeline,true);
                }finally{
                    destinationPipeline.setPhase(WorldRenderingPhase.NONE);
                    destinationPipeline.finalizeLevelRendering();
                }
                if(draws<=0)return null;
                if(!outputLogged){
                    LOG.info("PORTAL_DESTINATION_IRIS finalized {} real destination terrain layers; distinctView=true daylight={}",draws,sky.daylight());
                    outputLogged=true;
                }
            }
            return image;
        }catch(RuntimeException|LinkageError e){
            failed=true;
            LOG.warn("PORTAL_DESTINATION_IRIS isolated terrain pass failed; not compositing",e);
            return null;
        }finally{
            afterNativeTerrainBatch();
            active=null;
            targetOverride=null;
            cameraOverride=null;
            pairedExit=null;
            mc.level=source;
            mc.smartCull=sourceCull;
            if(NATIVE_GAME)game.realwalkers$bindPortalRenderFields(gameCamera,gameLight,gameHand);
            if(NATIVE_WORLD&&viewAccess!=null){
                viewAccess.realwalkers$swapPortalViewRenderer(sourceRenderer);
                mc.hitResult=sourceHit;
                mc.getEntityRenderDispatcher().prepare(source,sourceCamera,mc.crosshairPickEntity);
                mc.getBlockEntityRenderDispatcher().prepare(source,sourceCamera,sourceHit);
            }
            ws.setBlockStateIds(oldBlocks); ws.setBlockTypeIds(oldTypes);
            ws.setEntityIds(oldEntities); ws.setItemIds(oldItems); ws.setVertexFormat(oldFormat);
            ws.setAmbientOcclusionLevel(oldAo); ws.setUseSeparateAo(oldSeparateAo);
            ws.setDisableDirectionalShading(oldDirectional); ws.setVoxelizeLightBlocks(oldVoxelize);
            ws.setSeparateEntityDraws(oldEntityDraws);
            if(!oldReload)ws.clearReloadRequired();
            uniforms.setGbufferModelView(oldModel);
            uniforms.setGbufferProjection(oldProjection);
            uniforms.setFogColor((float)oldFog.x(),(float)oldFog.y(),(float)oldFog.z());
            sourceTarget.bindWrite(true);
            if(TARGET_DEPTH_SEED){
                com.mojang.blaze3d.systems.RenderSystem.depthMask(sourceDepthMask);
                com.mojang.blaze3d.systems.RenderSystem.depthFunc(sourceDepthFunc);
            }
        }
    }

    /** QA captures both buffers from the same populated native frame, never from source Heaven. */
    public static void beforeFinalComposite(Object owner){
        if(CAPTURE_DIR==null||active==null||active!=owner||capturedBefore||worldRenderer==null
            ||worldRenderer.countRenderedSections()<=0)return;
        capturedBefore=true;
        try{
            var f=IrisRenderingPipeline.class.getDeclaredField("renderTargets");
            if(!f.trySetAccessible())throw new IllegalAccessException("Iris renderTargets");
            var buffers=(net.irisshaders.iris.targets.RenderTargets)f.get(active);
            var albedo=buffers.get(0);
            if(albedo!=null){
                LOG.info("PORTAL_NATIVE_ALBEDO fb={} main={} alternate={} depth={}",
                    image.frameBufferId,albedo.getMainTexture(),albedo.getAltTexture(),buffers.getDepthTexture());
                dumpColor("target-gbuffer-main.png",albedo.getMainTexture(),albedo.getWidth(),albedo.getHeight());
                dumpColor("target-gbuffer-alt.png",albedo.getAltTexture(),albedo.getWidth(),albedo.getHeight());
            }
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            LOG.warn("PORTAL_NATIVE_CAPTURE could not read target G-buffer",failure);
        }
    }

    private static final java.util.Set<String> capturedComparisons=new java.util.HashSet<>();

    /** Same frame, same mapped camera: raw destination vs the aperture in the source output. */
    static void captureApertureComparison(RenderTarget destination,RenderTarget output,ClientLevel source){
        if(CAPTURE_DIR==null||destination!=image||destination==output||!nativeTerrainProven(boundWorld))return;
        String dir=source.dimension().location().toString().replace(':','_')+"_to_"
            +boundWorld.dimension().location().toString().replace(':','_');
        if(!capturedComparisons.add(dir))return;
        dumpColor(dir+"-destination.png",destination.getColorTextureId(),destination.width,destination.height);
        dumpColor(dir+"-aperture.png",output.getColorTextureId(),output.width,output.height);
        LOG.info("PORTAL_DETAIL_COMPARE pair={} target={}x{} source={}x{}",
            dir,destination.viewWidth,destination.viewHeight,output.viewWidth,output.viewHeight);
    }

    private static void dumpColor(String filename,int texture,int width,int height){
        if(texture<=0||width<1||height<1||width>4096||height>4096)return;
        int previous=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        try(var pixels=new com.mojang.blaze3d.platform.NativeImage(width,height,false)){
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(texture);
            pixels.downloadTexture(0,true);
            pixels.flipY();
            pixels.writeToFile(java.nio.file.Path.of(CAPTURE_DIR).resolve(filename));
            LOG.info("PORTAL_NATIVE_CAPTURE saved {} at {}x{}",filename,width,height);
        }catch(java.io.IOException|RuntimeException failure){
            LOG.warn("PORTAL_NATIVE_CAPTURE could not save {}",filename,failure);
        }finally{com.mojang.blaze3d.platform.GlStateManager._bindTexture(previous);}
    }

    private static void sampleNativeVisibility(net.minecraft.client.Camera camera){
        long now=System.nanoTime();
        if(now-lastVisibilitySample<5_000_000_000L)return;
        lastVisibilitySample=now;
        var sodium=net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer.instanceNullable();
        int oldRead=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        java.util.HashSet<Integer> colors=new java.util.HashSet<>();
        float closest=1f;
        try(org.lwjgl.system.MemoryStack scratch=org.lwjgl.system.MemoryStack.stackPush()){
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER,image.frameBufferId);
            var rgba=scratch.malloc(4);
            var depth=scratch.mallocFloat(1);
            for(int x=2;x<=8;x+=2)for(int y=2;y<=8;y+=2){
                org.lwjgl.opengl.GL11.glReadPixels(image.viewWidth*x/10,image.viewHeight*y/10,1,1,
                    org.lwjgl.opengl.GL11.GL_RGBA,org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,rgba);
                colors.add(rgba.getInt(0));
                org.lwjgl.opengl.GL11.glReadPixels(image.viewWidth*x/10,image.viewHeight*y/10,1,1,
                    org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT,org.lwjgl.opengl.GL11.GL_FLOAT,depth);
                closest=Math.min(closest,depth.get(0));
            }
        }finally{
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER,oldRead);
        }
        LOG.info("PORTAL_NATIVE_VISIBILITY camera={} pitch={} rendered={} sodium={} ready={} colors16={} minDepth={}",
            camera.getPosition(),camera.getXRot(),worldRenderer.countRenderedSections(),
            sodium==null?-1:sodium.getVisibleChunkCount(),sodium!=null&&sodium.isTerrainRenderComplete(),colors.size(),closest);
    }

    private static final class DestinationCamera extends net.minecraft.client.Camera {
        private boolean mapped;
        DestinationCamera(net.minecraft.client.Camera source,ClientLevel target,double dx,double dy,double dz){
            setup(target,source.getEntity(),source.isDetached(),false,1f);
            setRotation(source.getYRot(),source.getXRot(),0f);
            var p=source.getPosition();
            setPosition(p.x-dx,p.y-dy,p.z-dz);
            mapped=true;
        }
        @Override public void setup(net.minecraft.world.level.BlockGetter world,net.minecraft.world.entity.Entity owner,
                boolean detached,boolean reverse,float partial){
            if(!mapped)super.setup(world,owner,detached,reverse,partial);
        }
    }
}
