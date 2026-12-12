package dev.realwalkers.worldgen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/** Optional fixed-view QA: actual JJ noise-derived surface, drawn behind native terrain. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class FarHorizonQaClient {
    private static final boolean ENABLED = Boolean.getBoolean("realwalkers.qaJjHorizon");
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        var thread = new Thread(r,"JJ horizon QA");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("jj_horizon_qa");
    private static final RenderType BACKGROUND = RenderType.create("jj_horizon_qa",
        DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 1024, false, false,
        RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
            .setCullState(RenderStateShard.NO_CULL)
            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(false));
    private static ClientLevel scene;
    private static Future<FarHorizonGrid> pending;
    private static VertexBuffer mesh;
    private static FarHorizonGrid.Key key, lastDrawn, lastPendingDraw;
    private static FarHorizonGrid resident;
    private static long nextRequest;
    private static boolean visible=true;
    private FarHorizonQaClient() {}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        var mc=Minecraft.getInstance();
        if (scene!=mc.level) {
            if (pending!=null) pending.cancel(true);
            pending=null; resident=null; key=null; lastDrawn=null; lastPendingDraw=null; nextRequest=0; visible=true; scene=mc.level;
            if(mesh!=null) {mesh.close();mesh=null;}
        }
        if (pending!=null || System.nanoTime()<nextRequest || mc.player==null || scene==null || mc.getSingleplayerServer()==null ||
            !Level.OVERWORLD.equals(scene.dimension())) return;
        var server=mc.getSingleplayerServer();
        if (!"Voxy Seed Preview QA".equals(server.getWorldData().getLevelName())) return;
        var world=server.overworld();
        if (!(world.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen) ||
            world.getHeight()!=2096 || world.getMinBuildHeight()!=-64 || world.getSeed()!=162601L) return;
        // Read immutable generation definitions only. Never request or write any chunk.
        var settings=gen.generatorSettings().value();
        var noises=world.registryAccess().registryOrThrow(Registries.NOISE).asLookup();
        var biomeSource=gen.getBiomeSource();
        int px=mc.player.getBlockX(), pz=mc.player.getBlockZ();
        var origin=new FarHorizonGrid.Key(Math.floorDiv(px,128)*128,Math.floorDiv(pz,128)*128);
        if(key!=null && Math.max(Math.abs(px-key.x()),Math.abs(pz-key.z()))<256) return;
        var previous=resident;
        nextRequest=System.nanoTime()+250_000_000L;
        lastPendingDraw=null;
        if(previous!=null) LOG.info("JJ_HORIZON_RECENTER old={} requested={}",previous.key(),origin);
        pending=WORKER.submit(() -> {
            long start=System.nanoTime();
            var random=RandomState.create(settings,noises,162601L);
            var query=new JjInterpolatedFarSurface(random.router().finalDensity(),settings.noiseSettings(),gen.getSeaLevel());
            var count=new int[1];
            var result=FarHorizonGrid.build(origin,previous,(x,z) -> {
                count[0]++;
                var y=query.at(x,z);
                int color;
                if(y.floor()<gen.getSeaLevel()) color=0x395a79;
                else if(y.surface()>1000) color=0xb5c3cb;
                else {
                    var b=biomeSource.getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock((int)y.surface()),
                                                    QuartPos.fromBlock(z),random.sampler());
                    color=b.value().getGrassColor(x,z);
                }
                return new FarHorizonGrid.Sample((float)y.surface(),(float)y.floor(),color);
            });
            LOG.info("JJ_HORIZON_CPU_COMPLETE origin={} reach={} total={} new={} elapsed_ms={}",origin,
                FarHorizonGrid.REACH,FarHorizonGrid.side()*FarHorizonGrid.side(),count[0],
                (System.nanoTime()-start)/1_000_000);
            return result;
        });
    }

    @SubscribeEvent public static void compare(InputEvent.Key event) {
        if (!ENABLED || mesh==null || Minecraft.getInstance().screen!=null ||
            event.getKey()!=GLFW.GLFW_KEY_F8 || event.getAction()!=GLFW.GLFW_PRESS) return;
        visible=!visible;
        LOG.info("JJ_HORIZON_VISIBLE {}",visible);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (!ENABLED || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY || scene==null ||
            Minecraft.getInstance().level!=scene || Minecraft.getInstance().getSingleplayerServer()==null) return;
        if (pending!=null && pending.isDone()) {
            try {
                var snapshot=pending.get();
                upload(snapshot);
                key=snapshot.key();
                resident=snapshot;
            } catch(Exception ex) {
                nextRequest=System.nanoTime()+5_000_000_000L;
                LOG.warn("JJ_HORIZON_FAILED",ex);
            }
            finally { pending=null; }
        }
        if (!visible || mesh==null || key==null) return;
        var cam=event.getCamera().getPosition();
        if (Math.abs(cam.x-key.x())>2048 || Math.abs(cam.z-key.z())>2048) return; // no stale background after a distant teleport
        Matrix4f view=new Matrix4f(event.getModelViewMatrix()).translate((float)(key.x()-cam.x),(float)-cam.y,
                                                                        (float)(key.z()-cam.z));
        Matrix4f projection=new Matrix4f(event.getProjectionMatrix());
        // Extend the perspective far plane for this background only, preserving FOV and camera.
        if (Math.abs(projection.m23()+1f)>.01f) return;
        float near=projection.m32()/(projection.m22()-1f), far=8192f;
        if(!Float.isFinite(near)||near<=0||near>=far)return;
        projection.m22(-(far+near)/(far-near)).m32(-2f*far*near/(far-near));
        BACKGROUND.setupRenderState();
        try {
            var shader=RenderSystem.getShader();
            if(shader==null) return;
            mesh.bind(); mesh.drawWithShader(view,projection,shader);
            if(!key.equals(lastDrawn)){
                lastDrawn=key;
                LOG.info("JJ_HORIZON_DRAW origin={} extent={} camera={}",key,FarHorizonGrid.REACH,cam);
            }
            if(pending!=null && !key.equals(lastPendingDraw)){
                lastPendingDraw=key;
                LOG.info("JJ_HORIZON_RETAINED origin={} camera={}",key,cam);
            }
        } finally { VertexBuffer.unbind();BACKGROUND.clearRenderState(); }
    }
    private static void upload(FarHorizonGrid grid) {
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        record Cell(int col, int row, int distanceSquared) {}
        var order = new java.util.ArrayList<Cell>(4096);
        for(int z=0;z<FarHorizonGrid.side()-1;z++)for(int x=0;x<FarHorizonGrid.side()-1;x++){
            int dx=grid.worldX(x)-grid.key().x(),dz=grid.worldZ(z)-grid.key().z();
            if(FarHorizonGrid.innerCell(dx,dz))continue;
            int a=dx+FarHorizonGrid.STEP/2,bz=dz+FarHorizonGrid.STEP/2;
            order.add(new Cell(x,z,a*a+bz*bz));
        }
        // Fixed-view sky underlay: far first, no writes to the real terrain depth buffer.
        order.sort(java.util.Comparator.comparingInt(Cell::distanceSquared).reversed());
        for(var c:order){
            int x=c.col(),z=c.row();
            vert(b,grid,x,z);vert(b,grid,x,z+1);vert(b,grid,x+1,z);
            vert(b,grid,x+1,z);vert(b,grid,x,z+1);vert(b,grid,x+1,z+1);
        }
        int cells=order.size();
        var next=new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            next.bind();
            try { next.upload(b.buildOrThrow()); }
            finally { VertexBuffer.unbind(); }
        } catch(RuntimeException ex){next.close();throw ex;}
        var old=mesh; mesh=next;
        if(old!=null)old.close(); // publish complete mesh before releasing old coverage
        LOG.info("JJ_HORIZON_UPLOAD cells={} triangles={} reach={}",cells,cells*2,FarHorizonGrid.REACH);
    }
    private static void vert(com.mojang.blaze3d.vertex.BufferBuilder b,FarHorizonGrid g,int x,int z){
        var s=g.point(x,z);
        int dx=g.worldX(x)-g.key().x(),dz=g.worldZ(z)-g.key().z(), rgb=s.color();
        double fog=Math.min(.78,Math.hypot(dx,dz)/6500.);
        int r=mix((rgb>>16)&255,174,fog),gg=mix((rgb>>8)&255,198,fog),blue=mix(rgb&255,223,fog);
        b.addVertex(dx,s.height()-1f,dz).setColor(r,gg,blue,255);
    }
    private static int mix(int a,int b,double w){return (int)Math.round(a+(b-a)*w);}
}
