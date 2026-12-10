import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import java.io.*;
public class AnimationGate {
 public static void main(String[] args)throws Exception {
  Path root=Path.of("viewer/living-skin/data/corpus-v1"),qa=Path.of("living-skin-qa");Files.createDirectories(qa);
  var lines=Files.readAllLines(root.resolve("manifest.tsv"));
  var ready=new StringBuilder("id\tregions\tstatus\n");var pending=new StringBuilder("id\tstatus\tannotation\n");var special=new ArrayList<String>();var unresolved=new ArrayList<String>();
  int pass=0,patches=0,failed=0;
  for(int i=1;i<lines.size();i++){
   String[] a=lines.get(i).split("\t",-1);int id=Integer.parseInt(a[0]);if(a[3].isEmpty()){pending.append(id+"\t"+a[2]+"\tinspect all UV faces\n");unresolved.add(lines.get(i));continue;}
   var regions=a[3].split(";");boolean all=true,isSpecial=regions.length>2;
   for(int j=0;j<regions.length;j++){int[] r=Arrays.stream(regions[j].split(",")).mapToInt(Integer::parseInt).toArray();int w=r[2]*4,h=r[3]*4;isSpecial|=r[1]>=16||r[1]<8||r[0]%32<8||r[0]%32>=16;
    BufferedImage im=ImageIO.read(root.resolve("patch/"+id+"/"+j+".png").toFile());
    int[] first=im.getRGB(0,0,w,h,null,0,w);boolean changes=false;
    for(int f=1;f<240&&!changes;f++)changes=!Arrays.equals(first,im.getRGB(f%15*w,f/15*h,w,h,null,0,w));
    all&=changes;patches++;
   }
   if(all){pass++;ready.append(id+"\t"+regions.length+"\t"+a[2]+"\n");if(isSpecial)special.add(lines.get(i));}
   else{failed++;pending.append(id+"\t"+a[2]+"\tconstant eye patch\n");unresolved.add(lines.get(i));}
  }
  Files.writeString(root.resolve("animated-ready.tsv"),ready);Files.writeString(qa.resolve("unprocessed-skins.tsv"),pending);
  // Internal QA only: full original atlas with every generated eye region outlined.
  sheets(root,qa,special,"special-eye");sheets(root,qa,unresolved,"unprocessed");
  if(pass<178||special.isEmpty())throw new IllegalStateException("No verified animation or multi-eye examples");
  System.out.println("ANIMATION_GATE verified="+pass+" of "+(pass+failed)+", all patches="+patches+", excluded="+failed+", special="+special.size());
 }
 static void sheets(Path root,Path qa,java.util.List<String> rows,String prefix)throws Exception{
  final int pageSize=40,cols=8,cell=144,scale=2;
  for(int start=0;start<rows.size();start+=pageSize){int n=Math.min(pageSize,rows.size()-start);BufferedImage sheet=new BufferedImage(cols*cell,((n+cols-1)/cols)*154,BufferedImage.TYPE_INT_RGB);Graphics2D g=sheet.createGraphics();g.setColor(new Color(28,38,49));g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());g.setFont(new Font("SansSerif",Font.PLAIN,12));
   for(int k=0;k<n;k++){String[] a=rows.get(start+k).split("\t",-1);int x=(k%cols)*cell+8,y=(k/cols)*154+6;BufferedImage src=ImageIO.read(root.resolve("skin/"+a[0]+".png").toFile());g.drawImage(src,x,y,64*scale,64*scale,null);g.setColor(Color.YELLOW);if(!a[3].isEmpty())for(String rr:a[3].split(";")){int[] r=Arrays.stream(rr.split(",")).mapToInt(Integer::parseInt).toArray();g.drawRect(x+r[0]*scale,y+r[1]*scale,r[2]*scale,r[3]*scale);}g.setColor(Color.WHITE);g.drawString("#"+a[0]+" "+a[1],x,y+143);}
   g.dispose();ImageIO.write(sheet,"png",qa.resolve(String.format("%s-%03d.png",prefix,start/pageSize)).toFile());
  }
 }
}
