import dev.reme.livingskin.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import java.io.*;

/** Incremental production from the authorized, immutable 2985-skin atlas corpus.
 * Existing assets never change. High-confidence classic eyes may pass automatic
 * production; complex multi-face matches remain internal candidates until an
 * explicit fingerprint-bound whole-skin annotation is supplied. */
public final class ExpandCorpus {
 static final int S=4,F=240,C=15,R=16;
 record Rect(int x,int y,int w,int h,int lidX,int lidY,Map<Integer,Integer> pupils){}
 record Pair(SkinCore.Face face,List<Rect> eyes,int score,boolean classic){}
 static int at(int[] a,int x,int y){return a[y*64+x];}
 static boolean opaque(int c){return (c>>>24)==255;}
 static int lum(int c){return (int)(.2126*((c>>>16)&255)+.7152*((c>>>8)&255)+.0722*(c&255));}
 static int range(int c){int r=c>>16&255,g=c>>8&255,b=c&255;return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));}
 static int dist(int a,int b){return Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));}
 static boolean white(int c){return opaque(c)&&lum(c)>=180&&range(c)<=66;}
 static boolean iris(int c){return opaque(c)&&!white(c)&&lum(c)<170;}
 static boolean inside(SkinCore.Face f,int x,int y){return x>=f.x()&&x<f.x()+f.w()&&y>=f.y()&&y<f.y()+f.h();}
 static boolean overlap(Rect a,Rect b){return a.x<b.x+b.w&&b.x<a.x+a.w&&a.y<b.y+b.h&&b.y<a.y+a.h;}
 static boolean visible(int[] p,SkinCore.Face face,List<SkinCore.Face> faces,int x,int y,int w,int h){
  if(face.outer())return true;
  var outer=faces.stream().filter(f->f.outer()&&f.part().equals(face.part())&&f.side().equals(face.side())).findFirst().orElseThrow();
  for(int j=0;j<h;j++)for(int i=0;i<w;i++)if((at(p,outer.x()+x-face.x()+i,outer.y()+y-face.y()+j)>>>24)!=0)return false;
  return true;
 }
 static Rect eye(int[] p,SkinCore.Face f,int x,int y,int w,int h,int lx,int ly,boolean dot){
  if(!inside(f,x,y)||!inside(f,x+w-1,y+h-1)||!inside(f,lx,ly))return null;
  int lid=at(p,lx,ly);if(!opaque(lid)||white(lid))return null;
  var irisPixels=new LinkedHashMap<Integer,Integer>();var backing=new ArrayList<Integer>();
  for(int j=0;j<h;j++)for(int i=0;i<w;i++){
   int c=at(p,x+i,y+j);if(!opaque(c))return null;
   if(white(c))backing.add(j*w+i);else if(!iris(c)||dist(c,lid)<56)return null;
  }
  if(dot){if(w!=1||h!=1||!iris(at(p,x,y))||dist(at(p,x,y),lid)<95||lum(lid)-lum(at(p,x,y))<48)return null;}
  else {
   if(backing.isEmpty()||backing.size()==w*h||backing.size()*3<w*h||backing.size()*3>2*w*h)return null;
   for(int i=0;i<w*h;i++)if(!backing.contains(i)){final int k=i;int near=backing.stream().min(Comparator.comparingInt(j->Math.abs(j%w-k%w)+Math.abs(j/w-k/w))).orElseThrow();irisPixels.put(i,near);}
  }
  return new Rect(x,y,w,h,lx,ly,Map.copyOf(irisPixels));
 }
 static int neighborhood(int[] p,SkinCore.Face f,int x,int y,int w,int h,int lid){
  int checked=0,matching=0;for(int yy=y-1;yy<=y+h;yy++)for(int xx=x-1;xx<=x+w;xx++){
   if(xx>=x&&xx<x+w&&yy>=y&&yy<y+h||!inside(f,xx,yy))continue;
   int c=at(p,xx,yy);if(!opaque(c))continue;checked++;if(dist(c,lid)<108)matching++;
  }return checked<4?0:100*matching/checked;
 }
 static List<Pair> detect(int[] p,boolean slim){
  var faces=SkinCore.faces(slim);var all=new ArrayList<Pair>();
  for(var f:faces){
   if(f.w()<4||f.h()<4)continue;
   // Scan the actual faces, not blank UV space: base and outer layers, body,
   // arms, legs, front/back/sides/top. Dots are candidates only.
   var hits=new ArrayList<Pair>();
   for(int w=1;w<=3;w++)for(int h=1;h<=2;h++){
    boolean dot=w==1&&h==1;if(w==1&&!dot)continue;
    for(int gap=1;gap<=3;gap++)for(int x=f.x();x+2*w+gap<=f.x()+f.w();x++)for(int y=f.y()+1;y+h<f.y()+f.h();y++){
     int xx=x+w+gap;
     if(Math.abs((x+xx+w)-(2*f.x()+f.w()))>1)continue;
     if(!visible(p,f,faces,x,y,w,h)||!visible(p,f,faces,xx,y,w,h))continue;
     Rect l=eye(p,f,x,y,w,h,x,y-1,dot),r=eye(p,f,xx,y,w,h,xx,y-1,dot);if(l==null||r==null)continue;
     int lc=at(p,l.lidX,l.lidY),rc=at(p,r.lidX,r.lidY);if(dist(lc,rc)>88)continue;
     int nl=neighborhood(p,f,x,y,w,h,lc),nr=neighborhood(p,f,xx,y,w,h,rc);if(nl<46||nr<46)continue;
     if(dot&&dist(at(p,x,y),at(p,xx,y))>82)continue;
     if(!dot){
      boolean mirror=true;for(int j=0;j<h;j++)for(int i=0;i<w;i++)if(white(at(p,x+i,y+j))!=white(at(p,xx+w-1-i,y+j)))mirror=false;
      if(!mirror)continue;
     }
     boolean faceFront=f.part().equals("head")&&f.side().equals("front");
     int localY=y-f.y();
     boolean classic=faceFront&&!dot&&w>=2&&localY>=3&&localY+h<=7&&nl>=60&&nr>=60&&dist(lc,rc)<72;
     // Auto-publication needs local bilateral skin-color support AND a similar
     // bridge between the eyes, not merely a white/black texture motif.
     for(int i=x+w;i<xx;i++)if(!opaque(at(p,i,y))||Math.min(dist(at(p,i,y),lc),dist(at(p,i,y),rc))>100)classic=false;
     int score=nl+nr+(classic?70:0)+(dot?-40:0)+w*6+h*4;
     hits.add(new Pair(f,List.of(l,r),score,classic));
    }
   }
   hits.sort(Comparator.comparingInt(Pair::score).reversed());
   // Collapse alternative rectangles around the same eye pixels, not different eyes.
   var kept=new ArrayList<Pair>();for(Pair a:hits){if(kept.stream().noneMatch(b->a.eyes.stream().anyMatch(e->b.eyes.stream().anyMatch(q->overlap(e,q)))))kept.add(a);}
   all.addAll(kept);
  }
  return all;
 }
 static String encode(Rect r){
  return r.x+","+r.y+","+r.w+","+r.h+","+r.lidX+","+r.lidY+":"+String.join(",",r.pupils.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e->e.getKey()+"/"+e.getValue()).toList());
 }
 static String defs(List<Rect> rs){return String.join(";",rs.stream().map(ExpandCorpus::encode).toList());}
 static AutoEyes.Plan plan(int id,int[] p,boolean slim,List<Rect> rs){
  var row=CorpusEyes.parse(id+"\t"+AutoEyes.fingerprint(p)+"\t"+(slim?"slim":"wide")+"\tanimate\t"+defs(rs));
  return CorpusEyes.make(p,row);
 }
 static String render(Path root,int id,boolean slim,AutoEyes.Plan plan)throws Exception{
  if(plan.eyes().isEmpty())throw new IllegalStateException("empty animation "+id);
  var descriptors=new ArrayList<String>();Path folder=root.resolve("patch/"+id);Files.createDirectories(folder);
  int j=0;
  for(var eye:plan.eyes()){
   int w=eye.patch().width()*S,h=eye.patch().height()*S;
   var sheet=new BufferedImage(C*w,R*h,BufferedImage.TYPE_INT_ARGB);
   int[] neutral=ContinuousEye.render(eye.patch(),new ContinuousEye.Pose(0,0,1,0),S);
   int[] closed=ContinuousEye.render(eye.patch(),new ContinuousEye.Pose(0,0,1,1),S);
   if(Arrays.equals(neutral,closed))throw new IllegalStateException("constant eye "+id);
   for(int i=0;i<neutral.length;i++)if((neutral[i]>>>24)!=(closed[i]>>>24))throw new IllegalStateException("alpha change "+id);
   for(int f=0;f<F;f++){
    double t=f/60.0,phase=(t+.1+Math.floorMod(SurfaceMotion.group(eye,slim),7)*.16)%2.4;
    double cl=ContinuousEye.blink(phase-.65,.085,.035,.19);
    int[] frame=ContinuousEye.render(eye.patch(),new ContinuousEye.Pose((eye.reverse()?-1:1)*Math.sin(t*Math.PI/2)*.42,Math.sin(t*Math.PI)*.22,1+Math.sin(t*Math.PI*1.5)*.18,cl),S);
    for(int i=0;i<frame.length;i++)if((frame[i]>>>24)!=(neutral[i]>>>24))throw new IllegalStateException("alpha change in frame "+id);
    sheet.setRGB(f%C*w,f/C*h,w,h,frame,0,w);
   }
   ImageIO.write(sheet,"png",folder.resolve(j+++".png").toFile());descriptors.add(eye.x()+","+eye.y()+","+eye.patch().width()+","+eye.patch().height());
  }
  return String.join(";",descriptors);
 }
 // Exact whole-atlas duplicates and identical visible head variants may reuse the
 // actual source Java patch sheets, never a fabricated generic blink.
 record Template(int id,String status,String regions){}
 static String headKey(int[] p,boolean slim){
  try{var md=java.security.MessageDigest.getInstance("SHA-256");md.update((byte)(slim?1:0));
   for(int y=0;y<16;y++)for(int x=0;x<64;x++){int c=at(p,x,y);md.update((byte)(c>>>24));md.update((byte)(c>>>16));md.update((byte)(c>>>8));md.update((byte)c);}
   return java.util.HexFormat.of().formatHex(md.digest());
  }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
 }
 static boolean frontOnly(String regions){
  if(regions.isEmpty())return false;for(String s:regions.split(";")){
   int[] a=Arrays.stream(s.split(",")).mapToInt(Integer::parseInt).toArray();
   if(a[1]<8||a[1]+a[3]>16||a[0]%32<8||a[0]%32+a[2]>16)return false;
  }return true;
 }
 static void transfer(Path root,int id,Template t)throws IOException{
  Path folder=root.resolve("patch/"+id);Files.createDirectories(folder);
  for(int j=0;j<t.regions.split(";").length;j++)Files.copy(root.resolve("patch/"+t.id+"/"+j+".png"),folder.resolve(j+".png"),StandardCopyOption.REPLACE_EXISTING);
 }
 static void selfTest(){
  int[] p=new int[4096];Arrays.fill(p,0xffb88763);for(int y=0;y<16;y++)for(int x=32;x<64;x++)p[y*64+x]=0;
  // A real paired iris pattern at non-pilot coordinates.
  p[12*64+9]=0xffeeeeee;p[12*64+10]=0xff243b56;p[12*64+13]=0xff243b56;p[12*64+14]=0xffeeeeee;
  var found=detect(p,false);if(found.stream().noneMatch(q->q.classic))throw new AssertionError("classic pair not recognized");
  // Occluded base pixels must never be published as a visible eye.
  p[12*64+41]=0xffaabbcc;if(detect(p,false).stream().anyMatch(q->q.classic))throw new AssertionError("occluded eye");
 }
 public static void main(String[] args)throws Exception{
  selfTest();
  Path root=Path.of("viewer/living-skin/data/corpus-v1"),qa=Path.of("living-skin-qa"),internal=qa.resolve("candidate-previews");Files.createDirectories(internal);
  var baseline=Files.readAllLines(root.resolve("manifest.tsv"));
  var out=new StringBuilder(baseline.getFirst()+"\n");var report=new StringBuilder("id\tstatus\tfingerprint\tmodel\tcandidate_groups\tall_eye_rectangles\tdecision\n");
  var reviewed=new HashMap<Integer,CorpusEyes.Row>();
  for(String line:Files.readAllLines(Path.of("viewer/living-skin/reviewed-eyes.tsv"))){if(line.isBlank()||line.startsWith("#"))continue;var r=CorpusEyes.parse(line);if(!r.status().equals("animate")||reviewed.putIfAbsent(r.index(),r)!=null)throw new IllegalArgumentException("review row "+r.index());}
  var fullTemplates=new HashMap<String,Template>();var headTemplates=new HashMap<String,Template>();
  for(int i=1;i<baseline.size();i++){
   String[] a=baseline.get(i).split("\t",-1);if(a[3].isEmpty())continue;
   int id=Integer.parseInt(a[0]);boolean slim=a[1].equals("slim");int[] pixels=ImageIO.read(root.resolve("skin/"+id+".png").toFile()).getRGB(0,0,64,64,null,0,64);
   var t=new Template(id,a[2],a[3]);fullTemplates.putIfAbsent(AutoEyes.fingerprint(pixels)+":"+slim,t);
   if(frontOnly(a[3])&&(a[2].startsWith("corpus:animate")||a[2].startsWith("exact:")))headTemplates.putIfAbsent(headKey(pixels,slim),t);
  }
  int old=0,added=0,manual=0,complex=0,candidates=0,transferred=0,invalidReviewed=0;
  for(int i=1;i<baseline.size();i++){
   String[] a=baseline.get(i).split("\t",-1);int id=Integer.parseInt(a[0]);boolean slim=a[1].equals("slim");
   BufferedImage im=ImageIO.read(root.resolve("skin/"+id+".png").toFile());int[] p=im.getRGB(0,0,64,64,null,0,64);
   var groups=detect(p,slim);var rs=groups.stream().flatMap(g->g.eyes.stream()).toList();String fingerprint=AutoEyes.fingerprint(p);
   String decision="pending";var override=reviewed.remove(id);
   if(override!=null&&!a[3].isEmpty()){old++;decision="existing-animation";}
   else if(override!=null&&(!override.fingerprint().equals(fingerprint)||override.slim()!=slim)){invalidReviewed++;decision="review-fingerprint-mismatch";System.err.println("ANNOTATION_REJECTED "+id+" fingerprint/model mismatch");}
   else if(override!=null){
    try{var approved=CorpusEyes.make(p,override);String regions=render(root,id,slim,approved);a[3]=regions;a[2]="reviewed:v2:"+id;manual++;decision="reviewed";}
    catch(IllegalArgumentException|IllegalStateException ex){invalidReviewed++;decision="review-required-invalid-manual";if(!a[3].isEmpty())throw ex;System.err.println("ANNOTATION_REJECTED "+id+" "+ex.getMessage());}
   }
   else if(!a[3].isEmpty()){old++;decision="existing-animation";}
   else if(a[2].equals("unresolved")&&fullTemplates.containsKey(fingerprint+":"+slim)){
    var t=fullTemplates.get(fingerprint+":"+slim);transfer(root,id,t);a[3]=t.regions;a[2]="transfer:exact:"+t.id;transferred++;decision="exact-atlas-transfer";
   }else if(a[2].equals("unresolved")&&headTemplates.containsKey(headKey(p,slim))&&groups.size()==1&&groups.getFirst().classic){
    var t=headTemplates.get(headKey(p,slim));transfer(root,id,t);a[3]=t.regions;a[2]="transfer:head:"+t.id;transferred++;decision="exact-head-transfer";
   }else if(a[2].equals("unresolved")&&groups.size()==1&&groups.getFirst().classic){try{var generated=plan(id,p,slim,rs);if(!generated.eyes().isEmpty()){a[3]=render(root,id,slim,generated);a[2]="auto:v2:"+id;added++;decision="auto-generated-classic";}}catch(IllegalArgumentException|IllegalStateException ex){decision="review-required-invalid-auto";}}
   else if(!groups.isEmpty()){candidates++;if(groups.size()>1||groups.stream().anyMatch(g->!g.face.part().equals("head")))complex++;decision="internal-review";
     // Build actual Java motion for non-overlapping candidate sets internally.
     if(rs.size()<=24){try{var candidate=plan(id,p,slim,rs);if(!candidate.eyes().isEmpty())render(internal,id,slim,candidate);}catch(IllegalArgumentException|IllegalStateException ex){decision="review-required-invalid-candidate";}}
   }
   if(!rs.isEmpty()||a[3].isEmpty())report.append(id+"\t"+a[2]+"\t"+fingerprint+"\t"+a[1]+"\t"+groups.size()+"\t"+defs(rs)+"\t"+decision+"\n");
   out.append(String.join("\t",a)).append('\n');
  }
  if(!reviewed.isEmpty()||old+manual<178)throw new IllegalStateException("baseline lost or unknown review IDs");
  Files.writeString(root.resolve("manifest.tsv"),out);
  Files.writeString(qa.resolve("eye-production-review.tsv"),report);
  Files.writeString(root.resolve("production.json"),"{\"source\":2985,\"retained\":"+old+",\"auto_generated\":"+added+",\"manually_reviewed\":"+manual+",\"transferred\":"+transferred+",\"rejected_annotations\":"+invalidReviewed+",\"internal_candidates\":"+candidates+",\"complex_candidates\":"+complex+"}\n");
  System.out.println("CORPUS_EXPANSION retained="+old+" auto_generated="+added+" reviewed="+manual+" transferred="+transferred+" rejected_annotations="+invalidReviewed+" internal_candidates="+candidates+" complex="+complex);
 }
}
