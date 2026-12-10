package dev.reme.livingskin;
import java.util.*;
/** Runtime adapter of the corpus eye detector. No original textures or baked sprite sheets shipped.
 * AUTO preserves explicit protection and only promotes a uniquely supported classic head pair.
 * HEAD and MULTI are deliberately opt-in alternatives; user corrections remain authoritative.
 */
public final class PresetEyes {
 public enum Mode { AUTO, HEAD, MULTI, MANUAL, ORIGINAL;
  public Mode next(){return values()[(ordinal()+1)%values().length];}
  public static Mode parse(String s){try{return valueOf(s);}catch(IllegalArgumentException|NullPointerException e){return AUTO;}}
 }
 private PresetEyes(){}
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
 static List<Pair> detect(int[] p,boolean slim,boolean allFaces){
  var faces=SkinCore.faces(slim);var all=new ArrayList<Pair>();
  for(var f:faces){
   if(f.w()<4||f.h()<4||(!allFaces&&!(f.part().equals("head")&&f.side().equals("front"))))continue;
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
 static AutoEyes.Plan detectedPlan(int id,int[] p,boolean slim,List<Rect> rs){
  var row=CorpusEyes.parse(id+"\t"+AutoEyes.fingerprint(p)+"\t"+(slim?"slim":"wide")+"\tanimate\t"+defs(rs));
  return CorpusEyes.make(p,row);
 }

 static boolean isHeadFront(AutoEyes.Eye e){return e.y()>=8&&e.y()+e.patch().height()<=16&&e.x()%32>=8&&e.x()%32+e.patch().width()<=16;}
 /** Runtime alpha guard. A transparent outer-layer pixel may not become a new eyelid or iris. */
 public static boolean safe(int[] source,boolean slim,AutoEyes.Eye e){
  int w=e.patch().width(),h=e.patch().height();
  var face=SkinCore.faces(slim).stream().filter(f->inside(f,e.x(),e.y())&&inside(f,e.x()+w-1,e.y()+h-1)).findFirst().orElse(null);
  if(face==null)return false;
  int[] open=e.patch().open(),closed=e.patch().lid(),back=e.patch().backing(),pupil=e.patch().pupil();
  boolean moves=false;
  for(int i=0;i<w*h;i++){
   int original=at(source,e.x()+i%w,e.y()+i/w);
   if(open[i]!=original||!opaque(original)||!opaque(closed[i])||!opaque(back[i])||((pupil[i]>>>24)!=0&&!opaque(pupil[i])))return false;
   moves|=open[i]!=closed[i];
  }
  return moves&&visible(source,face,SkinCore.faces(slim),e.x(),e.y(),w,h);
 }
 private static AutoEyes.Plan checked(int[] p,boolean slim,AutoEyes.Plan plan){
  var list=new ArrayList<AutoEyes.Eye>();
  for(var e:plan.eyes())if(list.size()<24&&safe(p,slim,e)&&list.stream().noneMatch(a->ManualEyes.overlap(a,e)))list.add(e);
  return new AutoEyes.Plan(plan.reason(),List.copyOf(list));
 }
 public static AutoEyes.Plan resolve(int[] p,boolean slim,Mode mode,List<ManualEyes.Mark> manual){
  if(mode==Mode.ORIGINAL)return new AutoEyes.Plan("preset:original",List.of());
  AutoEyes.Plan prior=checked(p,slim,AutoEyes.plan(p,slim)),chosen=prior;
  if(mode==Mode.MANUAL)chosen=new AutoEyes.Plan("preset:manual",List.of());
  else if(mode==Mode.AUTO&&prior.reason().equals("unresolved")){
   var groups=detect(p,slim,false);
   if(groups.size()==1&&groups.getFirst().classic())chosen=detectedPlan(0,p,slim,groups.getFirst().eyes());
  }else if(mode==Mode.HEAD){
   var head=prior.eyes().stream().filter(PresetEyes::isHeadFront).toList();
   if(!head.isEmpty())chosen=new AutoEyes.Plan("preset:head",head);
   else{var g=detect(p,slim,false).stream().max(Comparator.comparingInt(Pair::score)).orElse(null);chosen=g==null?new AutoEyes.Plan("preset:head:unresolved",List.of()):detectedPlan(0,p,slim,g.eyes());}
  }else if(mode==Mode.MULTI){
   var combined=new ArrayList<>(prior.eyes());
   var groups=new ArrayList<>(detect(p,slim,true));groups.sort(Comparator.comparingInt(Pair::score).reversed());
   for(var g:groups){
    var candidates=checked(p,slim,detectedPlan(0,p,slim,g.eyes())).eyes();
    if(candidates.size()!=g.eyes().size()||combined.size()+candidates.size()>24||candidates.stream().anyMatch(e->combined.stream().anyMatch(a->ManualEyes.overlap(a,e))))continue;
    combined.addAll(candidates);
   }
   chosen=new AutoEyes.Plan("preset:multi:review",List.copyOf(combined));
  }
  // Manual replacement is accepted only after alpha/UV/visibility validation.
  // Invalid manual regions must not remove an already good automatically recognized eye.
  var good=new ArrayList<ManualEyes.Mark>();
  for(var mark:manual){var e=ManualEyes.make(p,slim,mark);if(e!=null&&safe(p,slim,e))good.add(mark);}
  var result=checked(p,slim,ManualEyes.apply(p,slim,chosen,good));
  return new AutoEyes.Plan(mode==Mode.AUTO?result.reason():"preset:"+mode.name().toLowerCase(Locale.ROOT)+" / "+result.reason(),result.eyes());
 }
}
