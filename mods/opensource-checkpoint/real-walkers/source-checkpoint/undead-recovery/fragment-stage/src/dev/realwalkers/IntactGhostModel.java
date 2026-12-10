package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/** Stock poses, stock dimensions and UV shells. Only the four terminal profiles are cut. */
final class IntactGhostModel extends PlayerModel<Walker> {
 private record Patch(float[][] points,float[][] uv,int[] normal,boolean exposed){}
 private final List<Patch>[][] base,coat;
 private final ModelPart[] posed,shell;
 private static final int[][] D={{-1,0,0},{0,0,-1},{1,0,0},{0,0,1},{0,-1,0},{0,1,0}};
 private static final int[][][] C={
  {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},{{0,0,0},{0,1,0},{1,1,0},{1,0,0}},
  {{1,0,0},{1,1,0},{1,1,1},{1,0,1}},{{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
  {{0,0,0},{1,0,0},{1,0,1},{0,0,1}},{{0,1,0},{0,1,1},{1,1,1},{1,1,0}}
 };
 private int variant;
 @SuppressWarnings("unchecked")
 IntactGhostModel(ModelPart root,boolean slim){
  super(root,slim);
  posed=new ModelPart[]{rightArm,leftArm,rightLeg,leftLeg};
  shell=new ModelPart[]{rightSleeve,leftSleeve,rightPants,leftPants};
  base=(List<Patch>[][])new List<?>[4][12];
  coat=(List<Patch>[][])new List<?>[4][12];
  int arm=slim?3:4;
  int[] w={arm,arm,4,4}, x={slim?-2:-3,-1,-2,-2}, y={-2,-2,0,0};
  int[] u={40,32,0,16},v={16,48,16,48},ou={40,48,0,0},ov={32,48,32,48};
  for(int i=0;i<4;i++)for(int v0=0;v0<12;v0++){
   int[][] tips=GhostTipProfile.cut(w[i],i*47+v0);
   base[i][v0]=mesh(w[i],x[i],y[i],u[i],v[i],tips,0);
   coat[i][v0]=mesh(w[i],x[i],y[i],ou[i],ov[i],tips,.25f);
  }
 }
 @Override public void setupAnim(Walker actor,float phase,float amount,float age,float yaw,float pitch){
  super.setupAnim(actor,phase,amount,age,yaw,pitch);variant=Math.floorMod(actor.getUUID().hashCode(),12);
 }
 @Override public void renderToBuffer(PoseStack p,VertexConsumer v,int light,int overlay,int color){
  int bright=0x00D000D0;
  head.render(p,v,Math.max(light,bright),overlay,0x85DBF6FD);
  hat.render(p,v,Math.max(light,bright),overlay,0x55E5F8FF);
  body.render(p,v,Math.max(light,bright),overlay,0x61D6F4FC);
  jacket.render(p,v,Math.max(light,bright),overlay,0x37DFF6FF);
  for(int i=0;i<4;i++){
   draw(p,v,posed[i],base[i][variant],overlay,i<2,false);
   draw(p,v,shell[i],coat[i][variant],overlay,i<2,true);
  }
 }
 private static void draw(PoseStack stack,VertexConsumer v,ModelPart m,List<Patch> patches,int overlay,boolean arm,boolean coat){
  if(!m.visible)return;
  stack.pushPose();m.translateAndRotate(stack);var p=stack.last();
  for(Patch f:patches){
   int[] no=f.normal;
   float rim=no[0]!=0?.07f:0;
   for(int i=0;i<4;i++){
    float[] q=f.points[i];
    float k=Math.clamp((q[1]+(arm?2:0))/12,0,1);
    float a=(arm?.41f:.31f)-(arm?.28f:.27f)*k+rim*(1-k*.7f);
    if(coat)a*=.52f;
    if(f.exposed)a*=.63f;
    v.addVertex(p,q[0]/16,q[1]/16,q[2]/16).setColor(.85f,.97f,1f,a)
     .setUv(f.uv[i][0]/64,f.uv[i][1]/64).setOverlay(overlay).setLight(0x00D000D0).setNormal(p,no[0],no[1],no[2]);
   }
  }
  stack.popPose();
 }
 private static boolean has(int x,int y,int z,int w,int[][] tips){return x>=0&&x<w&&z>=0&&z<4&&y>=0&&y<12-tips[z][x];}
 private static List<Patch> mesh(int w,int x0,int y0,int u,int v,int[][] tips,float layer){
  var out=new ArrayList<Patch>();
  for(int x=0;x<w;x++)for(int y=0;y<12;y++)for(int z=0;z<4;z++){
   if(!has(x,y,z,w,tips))continue;
   for(int d=0;d<6;d++){
    int[] n=D[d];int a=x+n[0],b=y+n[1],c=z+n[2];
    if(has(a,b,c,w,tips))continue;
    boolean exposed=a>=0&&a<w&&b>=0&&b<12&&c>=0&&c<4;
    if(layer>0&&exposed)continue;
    float[][] p=new float[4][3],uv=new float[4][2];
    for(int j=0;j<4;j++){
     int[] o=C[d][j];int i=x+o[0],k=y+o[1],l=z+o[2];
     p[j]=new float[]{x0+i+n[0]*layer,y0+k+n[1]*layer,-2+l+n[2]*layer};
     int tx=switch(d){case 0->u+4-l;case 1->u+4+i;case 2->u+4+w+l;case 3->u+8+2*w-i;default->u+4+i+(d==5?w:0);};
     int ty=switch(d){case 4->v+4-l;case 5->v+l;default->v+4+k;};
     if(exposed&&d!=5){tx=u+4+Math.clamp(i,0,w);ty=v+4+Math.clamp(k,0,12);}
     uv[j]=new float[]{tx,ty};
    }
    out.add(new Patch(p,uv,n,exposed));
   }
  }
  return List.copyOf(out);
 }
}
