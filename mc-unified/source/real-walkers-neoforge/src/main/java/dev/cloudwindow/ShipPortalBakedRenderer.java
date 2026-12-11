package dev.cloudwindow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3d;
import org.joml.Matrix4dc;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static dev.cloudwindow.ShipPortalSpan.*;

/**
 * Optional CPU reference renderer for a bounded set of the hull's real baked block models.
 * The controller owns aperture stencil, buffer flushing, render-pass selection and suppression of
 * Sable's uncut hull. This class never changes global render state, the world, or a ship's identity.
 * This handles block-model layers, not separately dispatched BER, fluids or contraptions.
 */
final class ShipPortalBakedRenderer {
    record Sample(V p,double u,double v,double r,double g,double b,double a,
                  double overlayU,double overlayV,double lightU,double lightV,V normal) {
        Sample shift(V d){return new Sample(p.plus(d),u,v,r,g,b,a,overlayU,overlayV,lightU,lightV,normal);}
        Sample seamTo(Sample o,double t,Aperture gate){
            V q=new V(mix(p.x(),o.p.x(),t),mix(p.y(),o.p.y(),t),mix(p.z(),o.p.z(),t));
            return new Sample(gate.axis().with(q,gate.sourcePlane()),mix(u,o.u,t),mix(v,o.v,t),
                mix(r,o.r,t),mix(g,o.g,t),mix(b,o.b,t),mix(a,o.a,t),
                mix(overlayU,o.overlayU,t),mix(overlayV,o.overlayV,t),
                mix(lightU,o.lightU,t),mix(lightV,o.lightV,t),
                ShipPortalBakedRenderer.normal(new V(mix(normal.x(),o.normal.x(),t),mix(normal.y(),o.normal.y(),t),mix(normal.z(),o.normal.z(),t)),normal));
        }
    }
    record Split(List<Sample> source,List<Sample> target) {
        Split{source=List.copyOf(source);target=List.copyOf(target);}
        List<Sample> side(Side side){return side==Side.SOURCE?source:target;}
    }
    static Split split(List<Sample> quad,Aperture gate){
        if(quad.size()!=4)throw new IllegalArgumentException("expected one baked quad");
        boolean near=false,far=false;
        for(var v:quad){double s=gate.depth(v.p);near|=s<0;far|=s>0;}
        if(!far)return new Split(quad,List.of()); // coplanar face belongs to source, once
        if(!near)return new Split(List.of(),quad.stream().map(v->v.shift(gate.targetOffset())).toList());
        // Classify exactly once and use one interpolation result for both sides.
        var a=quad.getLast();double dp=gate.depth(a.p);
        var source=new ArrayList<Sample>(5);var target=new ArrayList<Sample>(5);
        for(var b:quad){
            double d=gate.depth(b.p);
            if(dp<0&&d>0||dp>0&&d<0){
                var seam=a.seamTo(b,dp/(dp-d),gate);
                source.add(seam);target.add(seam.shift(gate.targetOffset()));
            }
            if(d<=0)source.add(b);
            if(d>=0)target.add(b.shift(gate.targetOffset()));
            a=b;dp=d;
        }
        return new Split(source,target);
    }
    static List<Sample> asQuads(List<Sample> polygon){
        if(polygon.size()<3)return List.of();
        if(polygon.size()==4)return polygon;
        // An n-gon goes through a native QUADS layer as a triangle fan. Each repeated
        // last vertex produces a zero-area second triangle, not a face across the seam.
        var out=new ArrayList<Sample>(4*(polygon.size()-2));
        for(int i=1;i+1<polygon.size();i++){
            var c=polygon.get(i+1);
            out.add(polygon.getFirst());out.add(polygon.get(i));out.add(c);out.add(c);
        }
        return out;
    }
    static List<List<Sample>> captureBlock(BlockRenderDispatcher blocks,BlockAndTintGetter plot,BlockPos pos,
            BlockState state,ModelData data,RenderType layer,Matrix4dc plotToSource,boolean cullInternalFaces){
        // Block models can query exact plot neighbors and model data, but never use the
        // virtual plot coordinates as floats: add the BlockPos before the double transform.
        if(state.getRenderShape()!=RenderShape.MODEL||layer.mode()!=VertexFormat.Mode.QUADS)return List.of();
        var normals=new Matrix3d(plotToSource).invert().transpose();
        var collector=new Capture(v->{
            var p=plotToSource.transformPosition(new Vector3d(pos.getX()+v.x(),pos.getY()+v.y(),pos.getZ()+v.z()));
            return new V(p.x,p.y,p.z);
        }, v->{
            var n=normals.transform(new Vector3d(v.x(),v.y(),v.z()));
            return normal(new V(n.x,n.y,n.z),v);
        });
        blocks.renderBatched(state,pos,plot,new PoseStack(),collector,cullInternalFaces,
            RandomSource.create(state.getSeed(pos)),data,layer);
        return collector.finish();
    }
    /** Write to a per-side layer already opened by the dispatcher; scope the destination call to the real aperture stencil. */
    static int emit(Split split,Side side,V camera,V sceneTranslation,VertexFormat format,VertexConsumer out){
        var vertices=asQuads(split.side(side));
        for(var v:vertices){
            var p=v.p.plus(sceneTranslation).minus(camera);
            out.addVertex((float)p.x(),(float)p.y(),(float)p.z());
            if(format.contains(VertexFormatElement.COLOR))out.setColor(channel(v.r),channel(v.g),channel(v.b),channel(v.a));
            if(format.contains(VertexFormatElement.UV0))out.setUv((float)v.u,(float)v.v);
            if(format.contains(VertexFormatElement.UV1))out.setUv1((int)Math.round(v.overlayU),(int)Math.round(v.overlayV));
            if(format.contains(VertexFormatElement.UV2))out.setUv2((int)Math.round(v.lightU),(int)Math.round(v.lightV));
            if(format.contains(VertexFormatElement.NORMAL))out.setNormal((float)v.normal.x(),(float)v.normal.y(),(float)v.normal.z());
        }
        return vertices.size();
    }
    static final class Capture implements VertexConsumer {
        private final UnaryOperator<V> position,normal;
        private final ArrayList<List<Sample>> complete=new ArrayList<>();
        private final ArrayList<Sample> quad=new ArrayList<>(4);
        private V p,n;
        private float u,v;
        private int r,g,b,a,overlayU,overlayV,lightU,lightV;
        Capture(UnaryOperator<V> position,UnaryOperator<V> normal){this.position=position;this.normal=normal;}
        @Override public VertexConsumer addVertex(float x,float y,float z){
            flush();
            p=position.apply(new V(x,y,z));n=new V(0,1,0);r=g=b=a=255;u=v=0;overlayU=overlayV=lightU=lightV=0;
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a){this.r=r;this.g=g;this.b=b;this.a=a;return this;}
        @Override public VertexConsumer setUv(float u,float v){this.u=u;this.v=v;return this;}
        @Override public VertexConsumer setUv1(int a,int b){overlayU=a;overlayV=b;return this;}
        @Override public VertexConsumer setUv2(int a,int b){lightU=a;lightV=b;return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z){n=normal.apply(new V(x,y,z));return this;}
        private void flush(){
            if(p==null)return;
            quad.add(new Sample(p,u,v,r,g,b,a,overlayU,overlayV,lightU,lightV,n));p=null;
            if(quad.size()==4){complete.add(List.copyOf(quad));quad.clear();}
        }
        List<List<Sample>> finish(){
            flush();
            if(!quad.isEmpty())throw new IllegalStateException("block renderer emitted a partial quad");
            return List.copyOf(complete);
        }
    }
    private static int channel(double p){return Math.clamp((int)Math.round(p),0,255);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static V normal(V n,V fallback){
        double len=Math.sqrt(n.x()*n.x()+n.y()*n.y()+n.z()*n.z());
        return len>1e-9?new V(n.x()/len,n.y()/len,n.z()/len):fallback;
    }
    private ShipPortalBakedRenderer(){}
}
