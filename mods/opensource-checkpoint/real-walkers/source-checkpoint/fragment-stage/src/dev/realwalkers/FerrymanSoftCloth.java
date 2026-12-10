package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Low-resolution fabric surfaces, open at the joints; robe contact is solved from the posed legs. */
final class FerrymanSoftCloth {
    private static final int NIGHT=0xFF292D41,FOLD=0xFF353E54,DARK=0xFF202A39,BLUE=0xFF789EAF,LINEN=0xFFB4CACC;
    private static final int[] EDGE={0,1,0,2,0,4,1,3,1,5,2,3,2,6,3,7,4,5,4,6,5,7,6,7};
    private static final int ROWS=7, COLS=8;
    private static final float[] ENVELOPE=new float[ROWS*4], POINTS=new float[(COLS+1)*ROWS*3], LEGS=new float[48];
    private static final Matrix4f UNDO=new Matrix4f();
    private static final Vector3f TMP=new Vector3f(),A=new Vector3f(),B=new Vector3f(),N=new Vector3f();
    private FerrymanSoftCloth(){}
    static void draw(PoseStack stack,VertexConsumer v,PlayerModel<?> m,int light,float age,int id,boolean slim){
        if(m.head.visible){
            stack.pushPose();m.head.translateAndRotate(stack);
            // Curved voxelly cloth hood, with a recessed face opening and no solid cube over the skin.
            face(v,stack,light,NIGHT,-4.35f,-8.22f,-3.70f, 4.35f,-8.22f,-3.70f, 4.08f,-8.58f,2.53f, -4.08f,-8.58f,2.53f);
            face(v,stack,light,DARK,-4.08f,-8.58f,2.53f, 4.08f,-8.58f,2.53f, 3.67f,-7.83f,4.39f,-3.67f,-7.83f,4.39f);
            face(v,stack,light,DARK,-3.67f,-7.83f,4.39f,3.67f,-7.83f,4.39f,3.54f,-.67f,4.36f,-3.54f,-.67f,4.36f);
            for(int sign=-1;sign<=1;sign+=2){
                face(v,stack,light,NIGHT,sign*4.35f,-8.22f,-3.70f,sign*4.52f,-7.5f,2.42f,
                       sign*4.31f,-.78f,2.59f,sign*4.18f,-2.55f,-3.47f);
                face(v,stack,light,FOLD,sign*4.52f,-7.5f,2.42f,sign*3.67f,-7.83f,4.39f,
                       sign*3.54f,-.67f,4.36f,sign*4.31f,-.78f,2.59f);
            }
            stack.popPose();
        }
        if(m.body.visible){
            stack.pushPose();m.body.translateAndRotate(stack);
            UNDO.set(stack.last().pose()).invert();
            stack.popPose();leg(stack,m.rightLeg,0);leg(stack,m.leftLeg,24);
            stack.pushPose();m.body.translateAndRotate(stack);
            chest(v,stack,light);
            skirt(v,stack,light,age,id);
            stack.popPose();
        }
        sleeve(v,stack,light,m.rightArm,-1,slim,age);sleeve(v,stack,light,m.leftArm,1,slim,age+.9f);
    }
    private static void chest(VertexConsumer v,PoseStack p,int light){
        face(v,p,light,FOLD,-3.72f,-.20f,-2.43f,3.72f,-.20f,-2.43f,3.88f,8.66f,-2.51f,-3.88f,8.66f,-2.51f);
        face(v,p,light,DARK,-4.23f,-.18f,2.38f,4.23f,-.18f,2.38f,4.35f,9.84f,2.54f,-4.35f,9.84f,2.54f);
        for(int k=-1;k<=1;k+=2){
            face(v,p,light,NIGHT,k*4.3f,-.1f,-2.35f,k*4.3f,-.1f,2.45f,k*4.42f,10.40f,2.59f,k*4.42f,10.40f,-2.50f);
            face(v,p,light,BLUE,k*3.43f,.61f,-2.51f,k*2.75f,.59f,-2.55f,k*.68f,6.34f,-2.60f,k*1.32f,6.31f,-2.58f);
            face(v,p,light,NIGHT,k*.88f,8.86f,-2.70f,k*4.36f,8.88f,-2.68f,k*4.43f,10.21f,-2.70f,k*.88f,10.21f,-2.69f);
        }
        face(v,p,light,0xFF87785A,-.78f,8.88f,-2.77f,.78f,8.88f,-2.77f,.78f,10.17f,-2.78f,-.78f,10.17f,-2.78f);
    }
    private static void sleeve(VertexConsumer v,PoseStack p,int light,ModelPart arm,int side,boolean slim,float age){
        if(!arm.visible)return;float outer=side*(slim?2.34f:3.30f),inner=-side*.39f;
        float wave=.19f*(float)Math.sin(age*.14f);
        p.pushPose();arm.translateAndRotate(p);
        // Open at the inner arm and loose on the outside; no shell in the underarm gap.
        for(int k=-1;k<=1;k+=2){
            face(v,p,light,NIGHT,inner,-1.84f,k*2.29f,outer,-1.92f,k*2.35f,
              outer+side*.29f,3.05f,k*2.49f,inner,2.88f,k*2.29f);
            face(v,p,light,FOLD,inner,2.88f,k*2.29f,outer+side*.29f,3.05f,k*2.49f,
              outer+side*(.37f+wave),7.18f,k*2.57f,inner,6.77f,k*2.32f);
            face(v,p,light,BLUE,inner,6.62f,k*2.36f,outer+side*(.37f+wave),6.93f,k*2.60f,
              outer+side*(.37f+wave),7.19f,k*2.60f,inner,6.90f,k*2.36f);
        }
        face(v,p,light,NIGHT,outer,-1.92f,-2.35f,outer,-1.92f,2.35f,
          outer+side*(.36f+wave),7.18f,2.60f,outer+side*(.36f+wave),7.18f,-2.60f);
        p.popPose();
    }
    private static void leg(PoseStack p,ModelPart part,int dst){
        p.pushPose();part.translateAndRotate(p);var pose=p.last().pose();
        for(int i=0;i<8;i++){
            pose.transformPosition((i&1)==0?-2.26f/16:2.26f/16,(i&2)==0?0:12.16f/16,(i&4)==0?-2.26f/16:2.26f/16,TMP);
            UNDO.transformPosition(TMP);
            int x=dst+i*3;LEGS[x]=TMP.x*16;LEGS[x+1]=TMP.y*16;LEGS[x+2]=TMP.z*16;
        }
        p.popPose();
    }
    private static void skirt(VertexConsumer v,PoseStack p,int light,float age,int id){
        for(int row=0;row<ROWS;row++){
            float t=row/(float)(ROWS-1),y=10.12f+t*12.85f;
            int j=row*4;ENVELOPE[j]=-4.45f-.8f*t;ENVELOPE[j+1]=4.45f+.8f*t;ENVELOPE[j+2]=-2.65f-.41f*t;ENVELOPE[j+3]=2.63f+.87f*t;
            for(int l=0;l<2;l++)for(int e=0;e<EDGE.length;e+=2){
                int a=l*24+EDGE[e]*3,b=l*24+EDGE[e+1]*3;
                float ay=LEGS[a+1],by=LEGS[b+1],dy=by-ay;
                if(Math.abs(dy)<.001f||y<Math.min(ay,by)||y>Math.max(ay,by))continue;
                float q=(y-ay)/dy,x=LEGS[a]+q*(LEGS[b]-LEGS[a]),z=LEGS[a+2]+q*(LEGS[b+2]-LEGS[a+2]);
                ENVELOPE[j]=Math.min(ENVELOPE[j],x-.50f);ENVELOPE[j+1]=Math.max(ENVELOPE[j+1],x+.50f);
                ENVELOPE[j+2]=Math.min(ENVELOPE[j+2],z-.66f);ENVELOPE[j+3]=Math.max(ENVELOPE[j+3],z+.66f);
            }
            // A split skirt running from the left front edge, around the back, to the right front edge.
            for(int col=0;col<=COLS;col++){
                float wave=t*t*(.40f+.26f*(float)Math.sin(age*.12f+col*.93f+(id&3)));
                float xl=ENVELOPE[j]-wave,xr=ENVELOPE[j+1]+wave,front=ENVELOPE[j+2]-wave,back=ENVELOPE[j+3]+wave;
                // Explicit corners keep each segment on the outer skirt envelope.
                float x=switch(col){case 0->.58f+.12f*t;case 1,2,3->xr;case 4->0f;case 5,6,7->xl;default->-.58f-.12f*t;};
                float z=switch(col){case 0,1,7,8->front;case 2,6->(front+back)*.5f;default->back;};
                int o=(row*(COLS+1)+col)*3;POINTS[o]=x;POINTS[o+1]=y+(row==ROWS-1?.22f*(float)Math.sin(col*1.8+age*.11f):0);POINTS[o+2]=z;
            }
        }
        for(int row=0;row<ROWS-1;row++)for(int col=0;col<COLS;col++){
            int a=(row*(COLS+1)+col)*3,b=a+3,c=b+3*(COLS+1),d=c-3;
            int paint=col==0?LINEN:col==COLS-1?BLUE:col==3||col==5?DARK:col%2==0?FOLD:NIGHT;
            face(v,p,light,paint,POINTS[a],POINTS[a+1],POINTS[a+2],POINTS[b],POINTS[b+1],POINTS[b+2],
              POINTS[c],POINTS[c+1],POINTS[c+2],POINTS[d],POINTS[d+1],POINTS[d+2]);
        }
    }
    private static void face(VertexConsumer v,PoseStack p,int light,int c,float ax,float ay,float az,float bx,float by,float bz,
                             float cx,float cy,float cz,float dx,float dy,float dz){
        A.set(bx-ax,by-ay,bz-az);B.set(dx-ax,dy-ay,dz-az);A.cross(B,N);
        if(N.lengthSquared()<.000001f)return;N.normalize();
        var m=p.last();
        vtx(v,m,ax,ay,az,c,light,0,0);vtx(v,m,bx,by,bz,c,light,1,0);vtx(v,m,cx,cy,cz,c,light,1,1);vtx(v,m,dx,dy,dz,c,light,0,1);
    }
    private static void vtx(VertexConsumer v,PoseStack.Pose p,float x,float y,float z,int c,int light,float u,float w){
        v.addVertex(p,x/16,y/16,z/16).setColor(c).setUv(u,w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p,N.x,N.y,N.z);
    }
}
