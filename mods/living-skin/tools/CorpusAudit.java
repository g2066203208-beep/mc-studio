import dev.reme.livingskin.*;
import java.nio.file.*;import java.util.*;import java.util.zip.*;import javax.imageio.ImageIO;import java.awt.image.BufferedImage;
/** Run actual Java plans on a locally normalized ZIP, with all original PNG bytes unchanged. */
public final class CorpusAudit {
 public static void main(String[] args)throws Exception{
  var counts=new TreeMap<String,Integer>();var seen=new HashSet<String>();var matched=new HashSet<String>();int total=0,verified=0,regions=0,poses=0;var errors=new ArrayList<String>();
  try(var zip=new ZipFile(args[0]);var out=Files.newBufferedWriter(Path.of(args[1]))){
   out.write("index\tfingerprint\tmodel\tstatus\tregions\tvalidation\n");
   for(var en=zip.entries();en.hasMoreElements();){var entry=en.nextElement();if(!entry.getName().toLowerCase(Locale.ROOT).endsWith(".png"))continue;
    BufferedImage im;try(var stream=zip.getInputStream(entry)){im=ImageIO.read(stream);}if(im==null||im.getWidth()!=64||im.getHeight()!=64)throw new AssertionError(entry.getName());
    int[] a=im.getRGB(0,0,64,64,null,0,64);boolean slim=entry.getName().substring(entry.getName().lastIndexOf('/')+1).startsWith("Alex_");String fp=AutoEyes.fingerprint(a);seen.add(fp+"|"+slim);String status="error",valid="fail";int n=0;
    try{
     var plan=AutoEyes.plan(a,slim);n=plan.eyes().size();status=plan.reason();if(status.startsWith("corpus:"))matched.add(fp+"|"+slim);
     if(status.startsWith("corpus:invalid"))throw new AssertionError("exact annotation invalid");
     if(n>0){int[] orig=AutoEyes.upscale(a,4),atlas=orig.clone();BitSet mask=new BitSet(atlas.length);
      for(var e:plan.eyes()){
       for(int y=e.y()*4;y<(e.y()+e.patch().height())*4;y++)for(int x=e.x()*4;x<(e.x()+e.patch().width())*4;x++){int ix=y*256+x;if(mask.get(ix))throw new AssertionError("overlap");mask.set(ix);}
       AutoEyes.paint(atlas,4,e,new ContinuousEye.Pose(0,0,1,0));
      }
      if(!Arrays.equals(orig,atlas))throw new AssertionError("neutral mismatch");
      boolean changed=false;
      for(var pose:List.of(new ContinuousEye.Pose(.35,.2,1.2,.2),new ContinuousEye.Pose(-.35,-.2,.8,.65),new ContinuousEye.Pose(0,0,1,1))){
       for(var e:plan.eyes())AutoEyes.paint(atlas,4,e,pose);
       for(int i=0;i<atlas.length;i++)if(atlas[i]!=orig[i]){if(!mask.get(i))throw new AssertionError("outside region");changed=true;}
       poses++;
      }
      if(!changed)throw new AssertionError("no change in any pose");
      for(var e:plan.eyes())AutoEyes.paint(atlas,4,e,new ContinuousEye.Pose(0,0,1,0));if(!Arrays.equals(orig,atlas))throw new AssertionError("cannot restore");
      verified++;regions+=n;
     }
     valid="pass";
    }catch(RuntimeException|AssertionError ex){errors.add(total+":"+status+":"+ex);}
    String group=status.startsWith("corpus:")?status.substring(0,status.lastIndexOf(':')):status.startsWith("exact:")?"prior-exact":status.startsWith("protected:")?"prior-protected":status;
    counts.merge(group,1,Integer::sum);out.write(total+"\t"+fp+"\t"+(slim?"slim":"wide")+"\t"+status+"\t"+n+"\t"+valid+"\n");total++;
   }
  }
  System.out.println("files="+total+" unique="+seen.size()+" matched_reviewed="+matched.size()+" animated_validated="+verified+" regions="+regions+" poses="+poses+" counts="+counts+" errors="+errors.size());errors.forEach(System.out::println);
  if(!errors.isEmpty()||matched.size()!=CorpusEyes.records().size())System.exit(1);
 }
}
