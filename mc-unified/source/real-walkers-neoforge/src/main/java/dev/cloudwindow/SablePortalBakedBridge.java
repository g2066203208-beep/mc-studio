package dev.cloudwindow;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.RenderShape;
import org.joml.Matrix4d;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Optional Sable 2.0.6 vanilla bridge. Build alongside the QA adapter with Sable on the
 * classpath, not in an installation without Sable. It takes one interpolated render pose
 * for both perspectives, so source and target share exactly the same seam and identity.
 */
final class SablePortalBakedBridge {
    private static final long MAX_SCAN_CELLS=24_576;
    private static final int MAX_HULL_BLOCKS=1_024;
    private static final int MAX_QUADS=24_576;
    record VisualFrame(UUID id,List<ShipPortalLayerDraw.LayerFrame> layers,
                       boolean entirelyBakedStaticOpaque) {
        VisualFrame{layers=List.copyOf(layers);}
        // Until special dispatchers are bridged, a frame with e.g. a flowing block or chest lid
        // must never use this prototype to replace the live Sable hull wholesale.
    }

    private record CachedLayer(RenderType type,List<List<ShipPortalBakedRenderer.Sample>> baked) {
        CachedLayer{baked=List.copyOf(baked);}
    }
    private record BakedHull(UUID id,List<CachedLayer> layers,boolean complete) {
        BakedHull{layers=List.copyOf(layers);}
    }
    /** One crossing cache: callers change revision on a block/model/light or resource reload. */
    static final class Cache {
        private ClientSubLevel hull;
        private long revision;
        private BakedHull current;
        Optional<VisualFrame> capture(ClientSubLevel next,float partialTick,BlockRenderDispatcher blocks,
                                      ShipPortalSpan.Aperture gate,long freshRevision){
            if(!next.isFinalized()||!Float.isFinite(partialTick)){clear();return Optional.empty();}
            if(hull!=next||current==null||revision!=freshRevision){
                clear();
                current=bake(next,blocks).orElse(null);
                hull=next;revision=freshRevision;
            }
            return current==null?Optional.empty():Optional.of(pose(current,next,partialTick,gate));
        }
        void clear(){hull=null;current=null;revision=0;}
    }
    static Optional<VisualFrame> capture(ClientSubLevel hull,float partialTick,BlockRenderDispatcher blockRenderer,
            ShipPortalSpan.Aperture gate){
        return new Cache().capture(hull,partialTick,blockRenderer,gate,0);
    }
    private static Optional<BakedHull> bake(ClientSubLevel hull,BlockRenderDispatcher blockRenderer){
        if(!hull.isFinalized())return Optional.empty();
        var plot=hull.getPlot();
        var bounds=plot.getBoundingBox();
        long nx=(long)bounds.maxX()-bounds.minX()+1,ny=(long)bounds.maxY()-bounds.minY()+1,nz=(long)bounds.maxZ()-bounds.minZ()+1;
        if(nx<=0||ny<=0||nz<=0||nx>MAX_SCAN_CELLS||ny>MAX_SCAN_CELLS||nz>MAX_SCAN_CELLS||nx*ny*nz>MAX_SCAN_CELLS)
            return Optional.empty();
        var level=hull.getLevel();
        var plotIdentity=new Matrix4d();
        boolean complete=true;
        int blocks=0,quads=0;
        var layerOrder=new LinkedHashSet<>(RenderType.chunkBufferLayers());
        var sorted=new java.util.LinkedHashMap<RenderType,List<List<ShipPortalBakedRenderer.Sample>>>();
        for(int x=bounds.minX();x<=bounds.maxX();x++)
            for(int y=bounds.minY();y<=bounds.maxY();y++)
                for(int z=bounds.minZ();z<=bounds.maxZ();z++){
                    var pos=new BlockPos(x,y,z);
                    var chunk=plot.getChunk(new ChunkPos(pos));
                    if(chunk==null)return Optional.empty(); // partial plots must not replace original
                    var state=chunk.getBlockState(pos);
                    if(state.isAir())continue;
                    if(++blocks>MAX_HULL_BLOCKS)return Optional.empty();
                    // Source biome, state, seeds, and per-block ModelData are shared by both halves.
                    if(!state.getFluidState().isEmpty()||state.hasBlockEntity())complete=false;
                    if(state.getRenderShape()!=RenderShape.MODEL){complete=false;continue;}
                    var data=java.util.Objects.requireNonNullElse(level.getModelDataManager().getAt(pos),net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
                    var model=blockRenderer.getBlockModel(state);
                    var types=model.getRenderTypes(state,RandomSource.create(state.getSeed(pos)),data);
                    for(var layer:types){
                        if(layer==RenderType.translucent()||layer==RenderType.tripwire()){complete=false;continue;}
                        layerOrder.add(layer);
                        var capture=ShipPortalBakedRenderer.captureBlock(blockRenderer,level,pos,state,data,layer,plotIdentity,true);
                        if(quads+capture.size()>MAX_QUADS)return Optional.empty();
                        quads+=capture.size();
                        var layerQuads=sorted.computeIfAbsent(layer,key->new ArrayList<>());
                        layerQuads.addAll(capture);
                    }
                }
        if(quads==0)return Optional.empty();
        var id=hull.getUniqueId();
        var frame=new ArrayList<CachedLayer>();
        for(var layer:layerOrder){
            var q=sorted.get(layer);
            if(q!=null&&!q.isEmpty())frame.add(new CachedLayer(layer,q));
        }
        return Optional.of(new BakedHull(id,frame,complete));
    }
    private static VisualFrame pose(BakedHull hull,ClientSubLevel live,float partialTick,ShipPortalSpan.Aperture gate){
        var transform=live.renderPose(Math.clamp(partialTick,0,1)).bakeIntoMatrix(new Matrix4d());
        var normals=new org.joml.Matrix3d(transform).invert().transpose();
        var layers=new ArrayList<ShipPortalLayerDraw.LayerFrame>();
        for(var layer:hull.layers){
            var split=new ArrayList<ShipPortalBakedRenderer.Split>(layer.baked.size());
            for(var quad:layer.baked){
                var transformed=new ArrayList<ShipPortalBakedRenderer.Sample>(4);
                for(var v:quad){
                    var p=transform.transformPosition(new org.joml.Vector3d(v.p().x(),v.p().y(),v.p().z()));
                    var n=normals.transform(new org.joml.Vector3d(v.normal().x(),v.normal().y(),v.normal().z())).normalize();
                    transformed.add(new ShipPortalBakedRenderer.Sample(new ShipPortalSpan.V(p.x,p.y,p.z),v.u(),v.v(),v.r(),v.g(),
                        v.b(),v.a(),v.overlayU(),v.overlayV(),v.lightU(),v.lightV(),new ShipPortalSpan.V(n.x,n.y,n.z)));
                }
                split.add(ShipPortalBakedRenderer.split(transformed,gate));
            }
            layers.add(new ShipPortalLayerDraw.LayerFrame(hull.id,layer.type,split));
        }
        return new VisualFrame(hull.id,layers,hull.complete);
    }

    private SablePortalBakedBridge(){}
}
