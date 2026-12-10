package dev.realwalkers;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Vector3f;

final class NightmareModel<T extends net.minecraft.world.entity.LivingEntity> extends PlayerModel<T> {
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/recovery_white.png");
    private static final RenderType SHADE=RenderType.entityTranslucentCull(WHITE);
    private static final int MAX_CACHED=32;
    private static final boolean MOB_COMBAT=net.neoforged.fml.ModList.get().isLoaded("better_mob_combat_reimagined");
    private static final class Mob {
        static boolean attacking(net.minecraft.world.entity.LivingEntity actor){
            return actor instanceof bmc_re.better_mob_combat.api.MobAnimationAccess a && a.bmc$isAttackAnimationActive();
        }
    }
    private static final int[] PART={0,1,1,2,3,4,5}, SIDE={0,-1,1,-1,1,-1,1};
    private static final float[] CY={-6,4,8,7,7,9,9};
    private final ModelPart[] bones,shells;
    private final int[][] dims;
    private final LinkedHashMap<UUID,Mesh> cache=new LinkedHashMap<>(32,.75f,true);
    private Mesh active;
    private boolean combat,far;
    private float clock,amount;
    private record Face(float[] p,float[] uv,int direction,int group){}
    private record Mesh(List<Face>[][] surface,List<Face>[] caps){}
    private static final int[][] N={{-1,0,0},{0,0,-1},{1,0,0},{0,0,1},{0,-1,0},{0,1,0}};
    private static final int[][][] CORNERS={
        {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},{{0,0,0},{0,1,0},{1,1,0},{1,0,0}},
        {{1,0,0},{1,1,0},{1,1,1},{1,0,1}},{{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
        {{0,0,0},{1,0,0},{1,0,1},{0,0,1}},{{0,1,0},{0,1,1},{1,1,1},{1,1,0}}
    };
    NightmareModel(ModelPart root,boolean slim){
        super(root,slim);
        bones=new ModelPart[]{head,body,rightArm,leftArm,rightLeg,leftLeg};
        shells=new ModelPart[]{hat,jacket,rightSleeve,leftSleeve,rightPants,leftPants};
        int arm=slim?3:4;
        // Width, height, depth, offsets in the original bone, and the two vanilla UV origins.
        dims=new int[][]{{8,8,8,-4,-8,0,0,32,0},{8,12,4,-4,0,16,16,16,32},
          {arm,12,4,slim?-2:-3,-2,40,16,40,32},{arm,12,4,-1,-2,32,48,48,48},
          {4,12,4,-2,0,0,16,0,32},{4,12,4,-2,0,16,48,0,48}};
    }
    @Override public void setupAnim(T actor,float phase,float speed,float age,float yaw,float pitch){
        super.setupAnim(actor,phase,speed,age,yaw,pitch);
        sample(actor,speed,age);
    }
    void sample(T actor,float speed,float age){
        active=cache.computeIfAbsent(actor.getUUID(),this::bake);
        if(cache.size()>MAX_CACHED)cache.pollFirstEntry();
        combat=WingCombatSignal.strength(actor,Math.clamp(age-actor.tickCount,0,1))>.05f
          || (MOB_COMBAT && Mob.attacking(actor));
        var camera=Minecraft.getInstance().cameraEntity;
        far=camera!=null&&camera.distanceToSqr(actor)>18*18;
        clock=age;amount=Math.clamp(speed,0,1);
    }
    void readFinalPose(PlayerModel<?> vanilla){
        head.copyFrom(vanilla.head);body.copyFrom(vanilla.body);
        rightArm.copyFrom(vanilla.rightArm);leftArm.copyFrom(vanilla.leftArm);
        rightLeg.copyFrom(vanilla.rightLeg);leftLeg.copyFrom(vanilla.leftLeg);
        head.visible=vanilla.head.visible;body.visible=vanilla.body.visible;
        rightArm.visible=vanilla.rightArm.visible;leftArm.visible=vanilla.leftArm.visible;
        rightLeg.visible=vanilla.rightLeg.visible;leftLeg.visible=vanilla.leftLeg.visible;
        hat.visible=vanilla.hat.visible;jacket.visible=vanilla.jacket.visible;
        rightSleeve.visible=vanilla.rightSleeve.visible;leftSleeve.visible=vanilla.leftSleeve.visible;
        rightPants.visible=vanilla.rightPants.visible;leftPants.visible=vanilla.leftPants.visible;
    }
    private static int band(int x,int z,int w,int d,double slope,double depth,int step,int shift,boolean split){
        if(!split)return 99;
        return 6+shift+Math.clamp((int)Math.round((x-(w-1)*.5)*slope+(z-(d-1)*.5)*depth)+(x>=step?1:0),-2,2);
    }
    @SuppressWarnings("unchecked")
    private Mesh bake(UUID id){
        List<Face>[][] face=(List<Face>[][])new List<?>[6][2];
        List<Face>[] caps=(List<Face>[])new List<?>[6];
        var rand=new SplittableRandom(id.getMostSignificantBits()^Long.rotateLeft(id.getLeastSignificantBits(),23));
        for(int b=0;b<6;b++){
            caps[b]=new ArrayList<>();
            int[] q=dims[b];int w=q[0],h=q[1],d=q[2];
            double slope=(rand.nextBoolean()?1:-1)*rand.nextDouble(.30,.81);
            double depth=rand.nextDouble(-.58,.59);
            int step=rand.nextInt(w),shift=rand.nextInt(-1,2);
            int[][][] g=new int[w][h][d];
            for(int x=0;x<w;x++)for(int z=0;z<d;z++)for(int y=0;y<h;y++)
                g[x][y][z]=y>=band(x,z,w,d,slope,depth,step,shift,b!=0)?1:0;
            for(int lyr=0;lyr<2;lyr++)face[b][lyr]=new ArrayList<>();
            // Merge rectangular runs in each plane; no per-pixel quads on broad skin surfaces.
            for(int s=0;s<6;s++){
                int axis=(s==0||s==2)?0:(s==1||s==3)?2:1;
                int a=(axis==0)?2:0, c=(axis==1)?2:1;
                int[] size={w,h,d};int[] n=N[s];
                for(int plane=0;plane<size[axis];plane++){
                    int[][] mask=new int[size[a]][size[c]];
                    for(int i=0;i<size[a];i++)for(int j=0;j<size[c];j++){
                        int[] xyz=new int[3];xyz[axis]=plane;xyz[a]=i;xyz[c]=j;
                        int x=xyz[0],y=xyz[1],z=xyz[2],ax=x+n[0],ay=y+n[1],az=z+n[2];
                        int current=g[x][y][z];
                        boolean exterior=ax<0||ax>=w||ay<0||ay>=h||az<0||az>=d;
                        mask[i][j]=exterior?1+current:g[ax][ay][az]!=current?3+current:0;
                    }
                    for(int i=0;i<size[a];i++)for(int j=0;j<size[c];j++){
                        int value=mask[i][j];if(value==0)continue;int I=i+1,J=j+1;
                        while(I<size[a]&&mask[I][j]==value)I++;
                        scan:while(J<size[c]){for(int k=i;k<I;k++)if(mask[k][J]!=value)break scan;J++;}
                        for(int k=i;k<I;k++)Arrays.fill(mask[k],j,J,0);
                        boolean cap=value>=3;int group=(value-1)%2;
                        if(cap&&axis!=1&&b>=2)continue;
                        for(int lyr=0;lyr<(cap?1:2);lyr++){
                            float[] p=new float[12],uv=new float[8];float margin=lyr==0?0:b==0?.50f:.25f;
                            int u=q[5+2*lyr],v=q[6+2*lyr];
                            for(int k=0;k<4;k++){
                                int[] corner=CORNERS[s][k],xyz=new int[3];
                                xyz[axis]=plane+corner[axis];xyz[a]=corner[a]==0?i:I;xyz[c]=corner[c]==0?j:J;
                                int x=xyz[0],y=xyz[1],z=xyz[2];
                                p[3*k]=q[3]+x+n[0]*margin;p[3*k+1]=q[4]+y+n[1]*margin;p[3*k+2]=z-d*.5f+n[2]*margin;
                                uv[2*k]=(switch(s){case 0->u+d-z;case 1->u+d+x;case 2->u+d+w+z;case 3->u+2*d+2*w-x;default->u+d+x+(s==5?w:0);})/64f;
                                uv[2*k+1]=(switch(s){case 4->v+d-z;case 5->v+z;default->v+d+y;})/64f;
                            }
                            var f=new Face(p,uv,s,group);
                            (cap?caps[b]:face[b][lyr]).add(f);
                        }
                    }
                }
            }
        }
        return new Mesh(face,caps);
    }
    private float shiftY(int part,int group){
        if(part==0)return -.9f;
        if(part==1)return group==0?-1.95f:1.95f;
        if(part>=4)return group==0?-1.45f:0; // lower fragment preserves stock foot height
        return group==0?-.64f:-.08f;
    }
    private float shiftX(int part,int group){
        if(part==0)return .12f;
        if(part==1)return group==0?-.53f:.49f;
        float sign=part%2==0?-1:1;
        if(part>=4)return group==0?sign*.46f:0;
        if(group==1)return 0; // the holding hand stays aligned with the weapon pivot
        return sign*(combat?.72f:1.58f);
    }
    @Override public void renderToBuffer(PoseStack p,VertexConsumer v,int light,int overlay,int tint){
        if(active==null)return;
        for(int i=0;i<6;i++)for(int lyr=0;lyr<2;lyr++){
            var part=bones[i];if(!part.visible||(lyr!=0&&!shells[i].visible))continue;
            p.pushPose();part.translateAndRotate(p);
            draw(active.surface[i][lyr],i,p,v,light,overlay,lyr==0?.83f:.64f,false);
            p.popPose();
        }
    }
    private void draw(List<Face> fs,int i,PoseStack p,VertexConsumer v,int light,int overlay,float opacity,boolean cap){
        var pose=p.last();
        for(var f:fs){
            int[] n=N[f.direction];float x=shiftX(i,f.group),y=shiftY(i,f.group);
            for(int k=0;k<4;k++)v.addVertex(pose,(f.p[k*3]+x)/16,(f.p[k*3+1]+y)/16,f.p[k*3+2]/16)
              .setColor(cap?.42f:.81f,cap?.19f:.79f,cap?.68f:.93f,opacity)
              .setUv(cap?.5f:f.uv[k*2],cap?.5f:f.uv[k*2+1]).setOverlay(overlay).setLight(light)
              .setNormal(pose,n[0],n[1],n[2]);
        }
    }
    private final org.joml.Matrix4f inverse=new org.joml.Matrix4f();
    private final Vector3f origin=new Vector3f();
    void shadows(PoseStack p,MultiBufferSource bs,int light){
        if(active==null)return;
        var v=bs.getBuffer(SHADE);int glow=Math.max(light,0x00900090);
        if(!far)for(int i=1;i<6;i++){
            p.pushPose();bones[i].translateAndRotate(p);draw(active.caps[i],i,p,v,glow,OverlayTexture.NO_OVERLAY,.58f,true);p.popPose();
        }
        inverse.set(p.last().pose()).invert();
        anchor(p,body,0,5.7f,-2.7f,origin);
        p.pushPose();body.translateAndRotate(p);p.translate(0,5.7/16,-2.7/16);
        p.mulPose(Axis.YP.rotation(clock*.040f));p.mulPose(Axis.ZP.rotation(.22f));
        box(p,v,-1.12f,-1.12f,-1.12f,1.12f,1.12f,1.12f,.07f,.044f,.11f,.98f,glow);
        box(p,v,-1.14f,-.34f,-1.14f,1.14f,-.11f,1.14f,.43f,.21f,.69f,.80f,glow);p.popPose();
        for(int j=0;j<PART.length;j++)if(!far||j==1||j==2||j==6)hand(p,v,j,light);
    }
    private Vector3f anchor(PoseStack p,ModelPart b,float x,float y,float z,Vector3f out){
        p.pushPose();b.translateAndRotate(p);p.last().pose().transformPosition(x/16,y/16,z/16,out);p.popPose();
        return inverse.transformPosition(out);
    }
    private final Vector3f endpoint=new Vector3f();
    private void hand(PoseStack p,VertexConsumer v,int j,int light){
        int id=PART[j],s=SIDE[j];boolean clear=combat&&id>=2&&id<=3;
        float gap=clear?1.50f:.66f;
        float wiggle=(float)Math.sin(clock*.15+j*1.30)*(.10f+.11f*amount);
        float x=(id==1?s*3.3f:s*((id<4?2.14f:1.56f)+gap))+(id>=2?s*wiggle:0);
        float z=id==0?3.9f:(id==1?1.7f:(clear?3.3f:1.25f)+gap);
        Vector3f end=anchor(p,bones[id],x,CY[j],z,endpoint);
        float ex=end.x,ey=end.y,ez=end.z;
        int links=far?2:4;
        for(int a=1;a<=links;a++){
            float t=a/(links+.45f),curve=t*(1-t);
            float px=origin.x+(ex-origin.x)*t+s*.15f*curve;
            float py=origin.y+(ey-origin.y)*t;
            float pz=origin.z+(ez-origin.z)*t+.34f*curve;
            p.pushPose();p.translate(px,py,pz);box(p,v,-.21f,-.26f,-.21f,.21f,.26f,.21f,.14f,.09f,.23f,.56f,light);p.popPose();
        }
        p.pushPose();bones[id].translateAndRotate(p);p.translate(x/16,CY[j]/16,z/16);
        p.mulPose(Axis.YP.rotation(s*(clear?-.45f:-.83f)));p.mulPose(Axis.ZP.rotation(s*.17f+wiggle*.22f));
        p.scale(.82f,.82f,.82f);
        box(p,v,-1.05f,-.65f,-.39f,1.05f,.69f,.43f,.16f,.095f,.24f,.76f,light);
        if(!far){
            for(int f=0;f<4;f++){
                float k=(f-1.5f)*.57f,len=(f==0||f==3)?.89f:1.16f;
                p.pushPose();p.translate(k/16,.50f/16,0);p.mulPose(Axis.XP.rotation((clear?.46f:.83f)+wiggle));
                box(p,v,-.19f,0,-.22f,.19f,len,.22f,.21f,.125f,.30f,.74f,light);
                p.translate(0,len/16,0);p.mulPose(Axis.XP.rotation(clear?.39f:.75f));
                box(p,v,-.15f,-.06f,-.17f,.15f,.63f,.17f,.26f,.15f,.36f,.68f,light);p.popPose();
            }
            box(p,v,-1.38f,-.35f,-.50f,-.92f,.43f,.12f,.23f,.14f,.34f,.72f,light);
        }
        p.popPose();
    }
    private static void box(PoseStack p,VertexConsumer v,float x,float y,float z,float x2,float y2,float z2,float r,float g,float b,float alpha,int light){
        var pose=p.last();
        for(int f=0;f<6;f++){
            var n=N[f];float q=f==4?1.16f:f==5?.65f:1;
            for(int[] c:CORNERS[f])v.addVertex(pose,(c[0]==0?x:x2)/16,(c[1]==0?y:y2)/16,(c[2]==0?z:z2)/16)
             .setColor(r*q,g*q,b*q,alpha).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n[0],n[1],n[2]);
        }
    }
}
