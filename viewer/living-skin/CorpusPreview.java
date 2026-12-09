import dev.reme.livingskin.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
/** Private preview pack: original PNGs and sparse 60fps patches from the actual Java compositor. */
public final class CorpusPreview {
 static final int S=4,F=240,C=15,R=16;
 static void write(ZipOutputStream z,String name,byte[] bytes)throws IOException{z.putNextEntry(new ZipEntry(name));z.write(bytes);z.closeEntry();}
 static byte[] png(BufferedImage im)throws IOException{var b=new ByteArrayOutputStream();ImageIO.write(im,"png",b);return b.toByteArray();}
 public static void main(String[] args)throws Exception{
  var manifest=new StringBuilder("LS-CORPUS-1\t60\t240\t15\t4\n");int count=0,animated=0,patches=0;
  try(var src=new ZipFile(args[0]);var out=new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))){
   for(var en=src.entries();en.hasMoreElements();){var e=en.nextElement();if(!e.getName().toLowerCase(Locale.ROOT).endsWith(".png"))continue;
    byte[] raw;try(var in=src.getInputStream(e)){raw=in.readAllBytes();}var im=ImageIO.read(new ByteArrayInputStream(raw));if(im==null||im.getWidth()!=64||im.getHeight()!=64)throw new IOException("invalid skin "+count);
    boolean slim=e.getName().substring(e.getName().lastIndexOf('/')+1).startsWith("Alex_");int[] pixels=im.getRGB(0,0,64,64,null,0,64);var plan=AutoEyes.plan(pixels,slim);
    if(plan.reason().startsWith("corpus:invalid"))throw new IOException("invalid exact rule "+count);
    write(out,"skin/"+count+".png",raw);var descriptors=new ArrayList<String>();
    for(int j=0;j<plan.eyes().size();j++){
     var eye=plan.eyes().get(j);int w=eye.patch().width()*S,h=eye.patch().height()*S;
     var sheet=new BufferedImage(C*w,R*h,BufferedImage.TYPE_INT_ARGB);
     for(int f=0;f<F;f++){
      double t=f/60.0,gx=Math.sin(t*Math.PI/2)*.5,gy=Math.sin(t*Math.PI)*.28,ds=1+Math.sin(t*Math.PI*1.5)*.25;
      double phase=(t+.1+Math.floorMod(SurfaceMotion.group(eye,slim),7)*.16)%2.4,cl=ContinuousEye.blink(phase-.65,.085,.035,.19);
      int[] frame=ContinuousEye.render(eye.patch(),new ContinuousEye.Pose(eye.reverse()?-gx:gx,gy,ds,cl),S);
      sheet.setRGB(f%C*w,f/C*h,w,h,frame,0,w);
     }
     write(out,"patch/"+count+"/"+j+".png",png(sheet));descriptors.add(eye.x()+","+eye.y()+","+eye.patch().width()+","+eye.patch().height());patches++;
    }
    if(!descriptors.isEmpty())animated++;
    manifest.append(count).append('\t').append(slim?"slim":"wide").append('\t').append(plan.reason()).append('\t').append(String.join(";",descriptors)).append('\n');count++;
   }
   write(out,"manifest.tsv",manifest.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
  System.out.println("CORPUS_PREVIEW files="+count+" animated="+animated+" patches="+patches);
 }
}
