package dev.realwalkers;

/** Twenty distinct actions, five expressive attitudes and ten individually timed phrasing patterns. */
public final class NpcPerformance {
 public enum Action{
  BREATHE,SHIFT_WEIGHT,LOOK_AROUND,STRETCH,EXPLAIN,LISTEN,AGREE,DISAGREE,OFFER,INSPECT,
  COUNT,WRAP,WIPE,CHECK_EQUIPMENT,SCAN,LISTEN_ALERT,RECOVER,COMPOSE,THANK,BECKON
 }
 public enum Part{HEAD,FACE,BODY,RIGHT_ARM,LEFT_ARM,RIGHT_LEG,LEFT_LEG}
 public enum Mood{CALM,FRIENDLY,CONCERNED,STERN,TIRED}
 public record Pose(float headX,float headY,float headZ,float bodyX,float bodyY,float bodyZ,
                    float rightX,float rightY,float rightZ,float leftX,float leftY,float leftZ,float rightLegX,float rightLegZ,float leftLegX,float leftLegZ,float mouth,float brow){}
 private record Rhythm(float prep,float stroke,float rest,float second,float emphasis,int duration){}
 private static final Rhythm[] RHYTHMS={
  new Rhythm(.14f,.34f,.67f,0,1,46), new Rhythm(.22f,.44f,.72f,0,.85f,62),
  new Rhythm(.12f,.29f,.58f,.77f,1.11f,51), new Rhythm(.20f,.37f,.48f,.71f,.89f,67),
  new Rhythm(.10f,.26f,.37f,.55f,1.17f,39), new Rhythm(.24f,.52f,.77f,0,1.13f,77),
  new Rhythm(.16f,.43f,.54f,.81f,.79f,70), new Rhythm(.30f,.46f,.69f,.86f,1.18f,83),
  new Rhythm(.11f,.36f,.61f,.91f,.88f,73), new Rhythm(.29f,.49f,.63f,.78f,1.02f,89)
 };
 public static final int COUNT=Action.values().length*Mood.values().length*RHYTHMS.length;
 private static final int STRIDE=1024;
 private static final Pose REST=new Pose(0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0);
 private static final Mood[] MOODS=Mood.values();
 private static final Action[] ACTIONS=Action.values();
 public static int code(Action a,Mood m,int rhythm){return 1+a.ordinal()*50+m.ordinal()*10+Math.floorMod(rhythm,10);}
 public static Action action(int code){return ACTIONS[(valid(code)-1)/50];}
 public static Mood mood(int code){return MOODS[((valid(code)-1)/10)%5];}
 private static int valid(int code){return Math.clamp(code,1,COUNT);}
 private static Rhythm rhythm(int code){return RHYTHMS[(valid(code)-1)%10];}
 public static int duration(int code){return rhythm(code).duration;}
 public static long pack(int code,long at){return code<1||code>COUNT?0:Math.max(0,at)*STRIDE+code;}
 public static int unpack(long packed){int n=(int)(packed%STRIDE);return n>0&&n<=COUNT?n:0;}
 public static long start(long packed){return packed/STRIDE;}
 private static float peak(float t,float a,float b,float c){
  if(t<=a||t>=c)return 0;
  float q=t<=b?(t-a)/(b-a):(c-t)/(c-b);
  return q*q*(3-2*q);
 }
 public static Pose sample(int code,float tick){
  if(code<1||code>COUNT||tick<=0||tick>=duration(code))return REST;
  var r=rhythm(code);float t=tick/r.duration;
  float env=peak(t,0,.5f,1), main=peak(t,r.prep*.35f,r.stroke,r.rest);
  float repeat=r.second==0?0:.67f*peak(t,r.rest*.83f,r.second,1);
  float a=(main+repeat)*r.emphasis,u=(float)Math.sin(t*6.2831853)*env;
  float v=(float)Math.sin(t*12.566371)*a;
  float hx=0,hy=0,hz=0,bx=0,by=0,bz=0,rx=0,ry=0,rz=0,lx=0,ly=0,lz=0,mouth=0,brow=0;
  switch(action(code)){
   case BREATHE->{bx=.055f*u;hz=.028f*a;rx=.045f*u;lx=.035f*u;}
   case SHIFT_WEIGHT->{bz=.13f*u;by=.055f*a;hz=-.13f*u;lz=.16f*a;rz=-.085f*a;}
   case LOOK_AROUND->{hy=.38f*u;hx=-.11f*a;by=.13f*u;rz=.08f*a;}
   case STRETCH->{hx=-.14f*a;bx=-.11f*a;rx=-.58f*a;lx=-.58f*a;rz=.26f*a;lz=-.26f*a;}
   case EXPLAIN->{rx=-.54f*a+.09f*v;ry=.18f*u;rz=.26f*a;lx=-.24f*a;lz=-.17f*a;mouth=.55f*a+.18f*v;}
   case LISTEN->{hx=.07f*u;hz=.13f*a;bx=.08f*a;lx=-.06f*a;brow=.17f*a;}
   case AGREE->{hx=.24f*v;hz=.03f*u;rx=-.18f*a;mouth=.25f*a;}
   case DISAGREE->{hy=.22f*v;hz=-.06f*a;rx=-.27f*a;rz=.18f*a;mouth=-.29f*a;}
   case OFFER->{bx=.075f*a;rx=-.68f*a;lx=-.23f*a;ry=-.19f*a;rz=.07f*a;mouth=.16f*a;}
   case INSPECT->{hx=.31f*a;hz=.11f*u;bx=.12f*a;rx=-.39f*a;ry=-.12f*a;brow=.23f*a;}
   case COUNT->{hx=.20f*a;rx=-.42f*a+.20f*v;ry=-.26f*a;lx=-.39f*a;ly=.23f*a;}
   case WRAP->{hx=.25f*a;bx=.05f*a;rx=-.48f*a;lx=-.49f*a;ry=-.23f*a;ly=.23f*a;lz=.08f*v;}
   case WIPE->{hx=.18f*a;by=.14f*v;rx=-.43f*a;ry=.32f*v;rz=.25f*a;lx=.13f*a;}
   case CHECK_EQUIPMENT->{hx=.18f*a;hy=-.15f*u;bx=.10f*a;rx=-.4f*a;lx=-.21f*a;ry=-.28f*a;}
   case SCAN->{hy=.47f*u;hz=.04f*a;by=.20f*u;hx=-.07f*a;rz=.09f*a;lz=-.09f*a;}
   case LISTEN_ALERT->{hy=-.21f*a;hz=.19f*a;bx=.08f*a;rx=-.22f*a;rz=.19f*a;brow=.3f*a;}
   case RECOVER->{hx=.32f*a;bx=.21f*a;rx=-.11f*a;lx=-.23f*a;mouth=-.34f*a;}
   case COMPOSE->{bx=-.10f*a;hx=-.09f*a;rz=.12f*a;lz=-.12f*a;mouth=-.2f*a;}
   case THANK->{bx=.14f*a;hx=.19f*a;rx=-.22f*a;ry=-.16f*a;mouth=.50f*a;}
   case BECKON->{rx=-.63f*a;ry=.13f*a;rz=.24f*a+.12f*v;hx=-.10f*a;mouth=.29f*a;}
  }
  switch(mood(code)){
   case CALM->{mouth+=.06f*env;hx-=.035f*env;}
   case FRIENDLY->{mouth+=.36f*env;hz+=.065f*env;brow+=.14f*env;rz+=.05f*env;}
   case CONCERNED->{mouth-=.18f*env;hx+=.09f*env;brow+=.36f*env;bx+=.04f*env;}
   case STERN->{mouth-=.37f*env;brow-=.32f*env;bz+=.045f*env;rx-=.055f*env;}
   case TIRED->{mouth-=.1f*env;hx+=.15f*env;bx+=.13f*env;brow-=.16f*env;lx+=.06f*env;}
  }
  float legX=0,legZ=0,otherX=0,otherZ=0;
  switch(action(code)){
   case SHIFT_WEIGHT->{legZ=-.10f*u;otherZ=.12f*u;legX=.11f*a;}
   case STRETCH->{legX=.20f*a;otherX=-.08f*a;legZ=-.08f*a;otherZ=.08f*a;}
   case CHECK_EQUIPMENT,INSPECT->{legX=.10f*a;otherX=-.06f*a;}
   case SCAN,LISTEN_ALERT->{legZ=-.095f*a;otherZ=.08f*a;}
   case RECOVER->{legX=.13f*a;otherX=.095f*a;legZ=-.034f*a;otherZ=.034f*a;}
   case THANK->{legX=.12f*a;otherX=-.1f*a;}
   case WIPE->{legX=.12f*a;otherZ=.074f*a;}
   case COMPOSE->{legX=-.05f*a;otherX=.065f*a;}
   default->{}
  }
  return new Pose(hx,hy,hz,bx,by,bz,rx,ry,rz,lx,ly,lz,legX,legZ,otherX,otherZ,mouth,brow);
 }
 public static boolean active(long token,long now){
  int id=unpack(token);return id!=0&&now-start(token)<duration(id);
 }
 private static Pose track(long global,long[] tracks,Part p,long tick,float partial){
  long own=tracks[p.ordinal()];long token=active(own,tick)?own:global;
  int id=unpack(token);return id==0?REST:sample(id,(float)(tick-start(token))+partial);
 }
 public static Pose mix(long global,long[] tracks,long tick,float partial){
  if(tracks.length!=7)throw new IllegalArgumentException("seven body tracks required");
  var h=track(global,tracks,Part.HEAD,tick,partial);
  var f=track(global,tracks,Part.FACE,tick,partial);
  var b=track(global,tracks,Part.BODY,tick,partial);
  var a=track(global,tracks,Part.RIGHT_ARM,tick,partial);
  var aa=track(global,tracks,Part.LEFT_ARM,tick,partial);
  var l=track(global,tracks,Part.RIGHT_LEG,tick,partial);
  var ll=track(global,tracks,Part.LEFT_LEG,tick,partial);
  return new Pose(h.headX,h.headY,h.headZ,b.bodyX,b.bodyY,b.bodyZ,a.rightX,a.rightY,a.rightZ,
                  aa.leftX,aa.leftY,aa.leftZ,l.rightLegX,l.rightLegZ,ll.leftLegX,ll.leftLegZ,f.mouth,f.brow);
 }
}
