package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Restores the pre-star gold eyes pass. One geometry voxel = one model pixel. */
final class AngelRankHalo {
    private static final float PIXEL=1f/16;
    private static final RenderType LIGHT=RenderType.eyes(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/halo_white.png"));
    // Original bright-gold palette, before the opaque-metal and pale-platinum passes.
    private static final int GOLD=0xffd0aa62, LIGHT_GOLD=0xffe3c782, TRIM=0xffaa8346;
    private record Cell(int x,int y,int z){}
    private record Face(Cell p,int side,int color){}
    private record Kit(List<Face> main,List<Face> orbit){}
    private static final int[][] FACES={
        {1,5,4,0},{6,7,3,2},{2,3,1,0},{5,7,6,4},{4,6,2,0},{3,7,5,1}
    };
    private static final int[][] NORMAL={{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};
    private static final Kit[] KITS=make();
    private static final List<Face> STAR=star();
    private AngelRankHalo(){}

    static void draw(int rank,float age,PoseStack pose,MultiBufferSource buffers){
        if(rank<1||rank>6)return;
        var kit=KITS[rank];
        var v=buffers.getBuffer(LIGHT);
        float t=age*.05f;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation(t*(.41f+rank*.045f)));
        // Rank three is a level cross in X/Z. Nothing stands upright on Y.
        if(rank!=3)pose.mulPose(Axis.ZP.rotation(.14f+.014f*rank));
        mesh(v,pose.last(),kit.main);
        pose.popPose();
        if(!kit.orbit.isEmpty()){
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(-t*.37f));
            pose.mulPose(Axis.ZP.rotation(rank==6?.86f:.16f));
            mesh(v,pose.last(),kit.orbit);
            pose.popPose();
        }
        if(rank==6){
            pose.pushPose();
            pose.translate(0,-.060f-.015f*Math.sin(t*1.4f),0);
            pose.mulPose(Axis.YP.rotation(t*.22f));
            mesh(v,pose.last(),STAR);
            pose.popPose();
        }
    }
    private static Kit[] make(){
        var result=new Kit[7];
        for(int rank=1;rank<=6;rank++){
            var a=new LinkedHashMap<Cell,Integer>();
            var b=new LinkedHashMap<Cell,Integer>();
            switch(rank){
                case 1 -> {
                    for(int z=-5;z<=5;z++)for(int x=-5;x<=5;x++){
                        int r=x*x+z*z;if(r>=16&&r<=25)put(a,x,0,z,GOLD);
                    }
                }
                case 2 -> trace(a,new int[][]{{-5,-6},{5,-6},{6,-5},{6,5},{5,6},{-5,6},{-6,5},{-6,-5}},0,LIGHT_GOLD);
                case 3 -> {
                    // Slim planar, tapering four-armed compass cross with lightly inset central relief
                    // supplied by the original palette, not by stacking geometry.
                    for(int z=-5;z<=5;z++)for(int x=-5;x<=5;x++){
                        int longSide=Math.max(Math.abs(x),Math.abs(z));
                        int shortSide=Math.min(Math.abs(x),Math.abs(z));
                        if(shortSide==0||(shortSide==1&&longSide<=3)){
                            int color=longSide>=4||longSide==0?LIGHT_GOLD:shortSide==1?TRIM:GOLD;
                            put(a,x,0,z,color);
                        }
                    }
                }
                case 4 -> {
                    trace(a,new int[][]{{-4,-6},{4,-6},{6,-4},{6,4},{4,6},{-4,6},{-6,4},{-6,-4}},0,GOLD);
                    for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})for(int k=-2;k<=2;k++){
                        int x=6*d[0]+k*d[1],z=6*d[1]+k*d[0];
                        put(a,x,-1,z,TRIM);
                        if(Math.abs(k)<=1)put(a,x,-2,z,GOLD);
                        if(k==0)put(a,x,-3,z,LIGHT_GOLD);
                    }
                }
                case 5 -> {
                    trace(a,new int[][]{{-4,-7},{4,-7},{8,-4},{8,4},{4,7},{-4,7},{-8,4},{-8,-4}},-1,GOLD);
                    trace(b,new int[][]{{-2,-5},{2,-5},{5,-2},{5,2},{2,5},{-2,5},{-5,2},{-5,-2}},2,LIGHT_GOLD);
                }
                case 6 -> {
                    trace(a,new int[][]{{-4,-8},{4,-8},{8,-4},{8,4},{4,8},{-4,8},{-8,4},{-8,-4}},0,GOLD);
                    trace(b,new int[][]{{-4,-7},{4,-7},{7,-4},{7,4},{4,7},{-4,7},{-7,4},{-7,-4}},-1,LIGHT_GOLD);
                }
                default -> throw new IllegalArgumentException();
            }
            result[rank]=new Kit(faces(a),faces(b));
        }
        return result;
    }
    private static List<Face> star(){
        var a=new LinkedHashMap<Cell,Integer>();
        for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            if(x*x+y*y+z*z<=7)put(a,x,y,z,y<0?LIGHT_GOLD:y==0?GOLD:TRIM);
        }
        return faces(a);
    }
    private static void trace(Map<Cell,Integer> cells,int[][] path,int y,int color){
        for(int j=0;j<path.length;j++){
            int[] p=path[j],q=path[(j+1)%path.length];
            int x=p[0],z=p[1],dx=Math.abs(q[0]-x),dz=Math.abs(q[1]-z);
            int sx=Integer.compare(q[0],x),sz=Integer.compare(q[1],z),error=dx-dz;
            while(x!=q[0]||z!=q[1]){
                put(cells,x,y,z,color);
                int twice=2*error;
                if(twice> -dz){error-=dz;x+=sx;}
                if(twice<dx){error+=dx;put(cells,x,y,z,color);z+=sz;}
            }
            put(cells,x,y,z,color);
        }
    }
    private static void put(Map<Cell,Integer> a,int x,int y,int z,int color){a.put(new Cell(x,y,z),color);}
    private static List<Face> faces(Map<Cell,Integer> cells){
        var out=new ArrayList<Face>();
        for(var entry:cells.entrySet()){
            Cell c=entry.getKey();
            for(int side=0;side<6;side++){
                var n=NORMAL[side];
                if(!cells.containsKey(new Cell(c.x+n[0],c.y+n[1],c.z+n[2])))
                    out.add(new Face(c,side,side==0?entry.getValue():shade(entry.getValue(),side==1?.76f:.88f)));
            }
        }
        return List.copyOf(out);
    }
    private static int shade(int c,float k){return 0xff000000|((int)(((c>>>16)&255)*k)<<16)
        |((int)(((c>>>8)&255)*k)<<8)|(int)((c&255)*k);}
    private static void mesh(VertexConsumer v,PoseStack.Pose p,List<Face> faces){
        for(Face f:faces){
            var c=f.p;var n=NORMAL[f.side];
            for(int i:FACES[f.side]){
                v.addVertex(p,(c.x-.5f+((i&1)!=0?1:0))*PIXEL,
                    (c.y+((i&2)!=0?1:0))*PIXEL,(c.z-.5f+((i&4)!=0?1:0))*PIXEL)
                    .setColor(f.color).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0xf000f0).setNormal(p,n[0],n[1],n[2]);
            }
        }
    }
}
