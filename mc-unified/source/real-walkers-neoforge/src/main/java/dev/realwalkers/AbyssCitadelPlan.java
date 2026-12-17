package dev.realwalkers;

import java.util.*;
/** Symmetric load-bearing massing with octagonal corners, four open city gates and a split silhouette. */
public final class AbyssCitadelPlan {
 public static final int BOTTOM=65,TOP=188,RADIUS=53;
 public enum Material { FOOTING, WALL, RIB, TILE, TINT, RUNE, LAMP }
 public record Cell(int x,int y,int z,Material material){}
 private static final List<Cell> PLAN=build();
 public static List<Cell> cells(){return PLAN;}
 private static List<Cell> build(){
  var out=new ArrayList<Cell>();
  for(int z=-RADIUS;z<=RADIUS;z++)for(int x=-RADIUS;x<=RADIUS;x++)
   for(int y=BOTTOM;y<=TOP;y++){
    var m=shape(x,y,z);
    if(m!=null)out.add(new Cell(x,y,z,m));
   }
  // Work a chunk at a time, from bottom to top, allowing bounded native scheduling.
  out.sort(Comparator.comparingInt((Cell p)->p.x>>4).thenComparingInt(p->p.z>>4)
    .thenComparingInt(Cell::y).thenComparingInt(Cell::z).thenComparingInt(Cell::x));
  return List.copyOf(out);
 }
 private static Material shape(int x,int y,int z){
  int ax=Math.abs(x),az=Math.abs(z),a=Math.max(ax,az),b=Math.min(ax,az),sum=ax+az;
  boolean street=b<=6;
  // Four legible gatehouses; arch rises stairwise, twin towers leave a clear portal from street to center.
  if(a>=46&&a<=53&&b<=14){
   if(b<=6&&y<=77+(6-b)/2)return null;
   int height=b>=8?94:85;
   if(y>height)return null;
   if(b>=8&&b<=13&&a>=48&&a<=51&&y>=74&&y<=90){
    if(b==10&&a==49&&y%6==2)return Material.LAMP;
    return null;
   }
   if(y==height&&((a+b)&3)==0)return null;
   if(y==71||y==83||y==height-1)return Material.TILE;
   if(a==53||b==14||b==8)return Material.RIB;
   return y<69?Material.FOOTING:Material.WALL;
  }
  // Continuous octagonal outer ring and alternating parapets, with no blind walk across the gates.
  if(a<=53&&sum<=92&&(a>=51||sum>=90)&&!street&&y<=79){
   if(y==79&&((x+z)&3)>1)return null;
   if(y==78||y==72)return Material.TILE;
   return y==65||b%9==0?Material.RIB:Material.WALL;
  }
  // Four tall embrasure bastions in the clipped corners, each hollow below its vaulted cap.
  if(ax>=22&&az>=22){
   int u=Math.abs(ax-32),v=Math.abs(az-32),r=Math.max(u,v);
   if(r<=9&&u+v<=15&&y<=114){
    boolean opening=(u==9&&v<3||v==9&&u<3)&&y<=73;
    if(opening)return null;
    if(y==114)return (r>=6&&((x+z)&3)<=1)?Material.RIB:null;
    if(y>=105){int cap=9-(y-104)/2;return r==cap?Material.TILE:null;}
    if(r<=6&&u+v<=11){
     if(y==81||y==94||y==103)return Material.TILE;
     return null;
    }
    if(y==70||y==92||y==104)return Material.TILE;
    if((u==9&&v==1||v==9&&u==1)&&y%11>=5&&y%11<=8)return Material.TINT;
    return (u>=8&&v>=5||v>=8&&u>=5)?Material.RIB:y<=68?Material.FOOTING:Material.WALL;
   }
  }
  // Eight diagonal flying buttresses. Undercrofts remain open below the spring line.
  if(a>=14&&a<=28&&b>=12&&b<=25&&Math.abs(ax-az)<=2){
   int terrace=145-(a-14)*4;
   if(y<=terrace&&y>=terrace-8)return y==terrace||ax==az?Material.RIB:Material.WALL;
   if((a==27||a==28)&&y>71&&y<=terrace-8)return Material.RIB;
  }
  // Existing nine-floor tower remains untouched: this is an outer relief skin only.
  if(a>=14&&a<=19&&b<=15&&y<=154){
   if(street&&y<=77)return null;
   if(a>=17&&b>=12){
    if(y<=103||a==17||y%10<=1)return y%10==0?Material.TILE:Material.RIB;
    return null;
   }
   if(a==14&&y%10<=1)return Material.TILE;
   if(a==14&&(b==7||b==15)&&!street)return Material.RIB;
   if(a==15&&b==8&&y%20==7)return Material.RUNE;
  }
  // Four prongs above the existing roof: the Lodestone at (0,155,0) and its approach stay clear.
  if(y>=156&&ax>=8&&az>=8){
   int u=Math.abs(ax-12),v=Math.abs(az-12),r=Math.max(u,v);
   int width=y<165?4:y<176?3:y<182?2:1;
   if(r<=width&&y<=188){
    if(y==188)return r==0?Material.LAMP:null;
    if(y%9==0&&r>=width-1)return Material.RUNE;
    if(r==width||y%7==0)return y%7==0?Material.TILE:Material.RIB;
   }
  }
  return null;
 }
 private AbyssCitadelPlan(){}
}
