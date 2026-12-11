package dev.cloudwindow;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import java.util.List;

import static dev.cloudwindow.ShipPortalSpan.*;
import static dev.cloudwindow.ShipPortalBakedRenderer.*;

public final class ShipPortalBakedRendererCheck {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void near(double a,double b){ok(Math.abs(a-b)<1e-6);}
    static Capture capture(){return new Capture(x->x,n->n);}
    static void baked(int[] vertices,int i,float x,float y,float u,float v){
        int at=i*8;
        vertices[at]=Float.floatToIntBits(x);
        vertices[at+1]=Float.floatToIntBits(y);
        vertices[at+2]=Float.floatToIntBits(0);
        vertices[at+3]=0xffffffff;
        vertices[at+4]=Float.floatToIntBits(u);
        vertices[at+5]=Float.floatToIntBits(v);
    }
    public static void main(String[] args){
        int[] data=new int[32];
        baked(data,0,-2,0,.25f,.125f);baked(data,1,2,0,.75f,.125f);
        baked(data,2,2,2,.75f,.5f);baked(data,3,-2,2,.25f,.5f);
        var mesh=capture();
        // Invoke the actual Minecraft baked-quad emission path, including NeoForge vertex extension.
        mesh.putBulkData(new PoseStack().last(),new BakedQuad(data,-1,Direction.SOUTH,null,true),
            new float[]{.3f,.8f,1f,.6f},.8f,.6f,.4f,1,
            new int[]{0x20_0010,0x80_0050,0xa0_0080,0x40_0030},0x0002_0003,false);
        var original=mesh.finish().getFirst();
        var gate=new Aperture(Axis.X,0,1,new V(64,192,-32));
        var halves=split(original,gate);
        ok(halves.source().size()==4&&halves.target().size()==4);
        var seam=halves.source().stream().filter(p->p.p().x()==0&&p.p().y()==0).findFirst().orElseThrow();
        near(seam.u(),.5);near(seam.v(),.125);near(seam.r(),(original.get(0).r()+original.get(1).r())*.5);
        near(seam.lightU(),48);near(seam.lightV(),80);near(seam.normal().z(),1);
        var farSeam=halves.target().stream().filter(p->p.p().x()==64&&p.p().y()==192).findFirst().orElseThrow();
        ok(farSeam.equals(seam.shift(gate.targetOffset())));
        var farSink=capture();
        ok(emit(halves,Side.TARGET,new V(1,2,3),new V(-64,-192,32),DefaultVertexFormat.BLOCK,farSink)==4);
        var joined=farSink.finish().getFirst();
        var seamInCamera=joined.stream().filter(p->p.p().x()==-1&&p.p().y()==-2).findFirst().orElseThrow();
        near(seamInCamera.p().z(),-3);near(seamInCamera.u(),.5);near(seamInCamera.lightV(),80);
        var off=List.of(original.get(0),original.get(1),original.get(2),
            new Sample(new V(1,2,0),0,0,0,0,0,255,0,0,0,0,new V(0,0,1)));
        var fan=split(off,gate);
        ok(asQuads(fan.source()).size()==4&&asQuads(fan.target()).size()==12);
        var flat=original.stream().map(v->v.shift(new V(-v.p().x(),0,0))).toList();
        ok(split(flat,gate).target().isEmpty());
        System.out.println("ShipPortalBakedRendererCheck: native baked quad carries atlas UV, shaded color, packed light and normal through source + camera-mapped destination, including 3/5-vertex fans.");
    }
}
