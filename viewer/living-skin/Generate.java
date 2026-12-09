import dev.reme.livingskin.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;

public class Generate {
  static final int S=4,N=256,F=240,COLS=15,ROWS=16;
  static final int SKIN=0xffbc8868,HAIR=0xff49302b,WHITE=0xfff7eee0;
  static void rect(int[] a,int x,int y,int w,int h,int c){for(int j=0;j<h;j++)for(int i=0;i<w;i++)a[(y+j)*64+x+i]=c;}
  static int[] skin(boolean slim,int style){
    int[] a=new int[4096];
    int[] colors={0xff487c83,0xff6b6e9b,0xff886749,0xff466b66,0xff705575,0xff566475};
    for(var f:SkinCore.faces(slim)){
      if(f.outer())continue;
      int c=f.part().equals("head")?SKIN:f.part().contains("leg")?0xff394958:colors[style];
      for(int y=0;y<f.h();y++)for(int x=0;x<f.w();x++){
        int v=((x+y)%5==0)?6:0;
        a[(f.y()+y)*64+f.x()+x]=c+v*0x010101;
      }
      if(f.part().equals("head")&&!f.side().equals("front")&&!f.side().equals("back"))rect(a,f.x(),f.y(),f.w(),f.h(),HAIR);
      if(f.part().contains("arm"))rect(a,f.x(),f.y()+f.h()-3,f.w(),3,SKIN);
    }
    rect(a,8,8,8,2,HAIR);rect(a,8,10,1,3,HAIR);rect(a,15,10,1,2,HAIR);
    rect(a,11,14,2,1,0xff845245);
    // Original two-layer hair fringe, jacket lapels, and striped fabric.
    rect(a,40,8,8,1,0xff67433b);rect(a,40,9,3,1,0xff67433b);rect(a,44,9,4,1,0xff51322c);
    rect(a,20,32+4,8,12,0xff526f79);
    for(int y=37;y<47;y++)for(int x=21;x<27;x++)a[y*64+x]=(x+y)%3==0?0xff74939b:0xff526f79;
    rect(a,23,36,2,12,0xff324b56);
    return a;
  }
  static ManualEyes.Mark eye(int[] a,int x,int y,int w,int h,int lid,int pupilColor,boolean pupil){
    rect(a,x,y,w,h,pupil?WHITE:pupilColor);
    int px=x+w/2,py=y+h/2;
    if(pupil){a[py*64+px]=pupilColor;if(h>2)a[(py-1)*64+px]=pupilColor;}
    return new ManualEyes.Mark(x,y,w,h,lid,pupil?py*64+px:-1,pupil?y*64+x:-1);
  }
  static void generate(Path out,int id)throws Exception{
    boolean slim=id%2==1;int[] a=skin(slim,id);List<ManualEyes.Mark> marks=new ArrayList<>();
    int blue=0xff306899,green=0xff397a55;
    switch(id){
      case 0 -> {marks.add(eye(a,9,12,2,1,11*64+9,blue,true));marks.add(eye(a,13,12,2,1,11*64+13,green,true));}
      case 1 -> {rect(a,10,10,4,4,SKIN);marks.add(eye(a,10,10,4,4,14*64+10,0xff704a99,true));}
      case 2 -> {rect(a,41,11,2,3,SKIN);rect(a,45,11,2,3,SKIN);marks.add(eye(a,41,12,2,2,11*64+41,0xffb34e51,true));marks.add(eye(a,45,12,2,2,11*64+45,blue,true));}
      case 3 -> {rect(a,24,8,8,8,0xff44314d);marks.add(eye(a,25,12,2,1,11*64+25,0xffd384dd,false));marks.add(eye(a,29,12,2,1,11*64+29,0xffd384dd,false));}
      case 4 -> {marks.add(eye(a,9,12,2,1,11*64+9,blue,true));marks.add(eye(a,13,12,2,1,11*64+13,green,true));marks.add(eye(a,21,25,2,2,24*64+21,0xff996a35,true));marks.add(eye(a,25,25,2,2,24*64+25,0xff996a35,true));marks.add(eye(a,5,26,2,2,25*64+5,0xffdf88bc,false));}
      case 5 -> {rect(a,8,10,8,4,0xff273740);rect(a,9,11,6,2,0xff6a95a5);}
    }
    var plan=ManualEyes.apply(a,slim,new AutoEyes.Plan("synthetic",List.of()),marks);
    if(plan.eyes().size()!=marks.size())throw new AssertionError("mark rejected "+id+" "+plan.eyes().size());
    var cloth=new SurfaceMotion.Mark(SurfaceMotion.Kind.CLOTH,20,36,8,12);
    BufferedImage sheet=new BufferedImage(COLS*N,ROWS*N,BufferedImage.TYPE_INT_ARGB);
    for(int f=0;f<F;f++){
      double t=f/60.0,gx=Math.sin(t*Math.PI/2)*.5,gy=Math.sin(t*Math.PI)*.28,ds=1+Math.sin(t*Math.PI*1.5)*.25;
      int[] atlas=AutoEyes.upscale(a,S);
      SurfaceMotion.paint(atlas,a,S,cloth,t,.18,id==5?0:1);
      for(var e:plan.eyes()){
        double phase=(t+.1+Math.floorMod(SurfaceMotion.group(e,slim),7)*.16)%2.4;
        double cl=ContinuousEye.blink(phase-.65,.085,.035,.19);
        AutoEyes.paint(atlas,S,e,new ContinuousEye.Pose(e.reverse()?-gx:gx,gy,ds,cl));
      }
      sheet.setRGB((f%COLS)*N,(f/COLS)*N,N,N,atlas,0,N);
    }
    ImageIO.write(sheet,"png",out.resolve("skin-"+id+".png").toFile());
    BufferedImage base=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);base.setRGB(0,0,64,64,a,0,64);ImageIO.write(base,"png",out.resolve("original-"+id+".png").toFile());
    System.out.println("LIVING_SKIN_JAVA_PREVIEW "+id+" regions="+plan.eyes().size());
  }
  public static void main(String[] args)throws Exception{Path out=Path.of(args[0]);Files.createDirectories(out);for(int i=0;i<6;i++)generate(out,i);}
}
