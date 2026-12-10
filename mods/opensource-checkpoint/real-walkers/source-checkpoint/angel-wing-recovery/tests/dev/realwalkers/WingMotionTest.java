package dev.realwalkers;
public final class WingMotionTest {
  public static void main(String[] args){
    var m=new WingMotion();
    m.update(0,0,false,0,false,0);
    float stand=m.sweep(1,.2f,0,0,true);
    if(stand==m.sweep(4,.2f,0,0,true)||stand!=-m.sweep(1,.2f,0,1,true))throw new AssertionError("idle");
    float neutral=m.backClearance(0);
    for(int t=1;t<8;t++)m.update(t,.62f,false,0,false,0);
    if(m.stride!=1||m.sweep(1,.2f,0,0,true)==m.sweep(1,1.8f,0,0,true))throw new AssertionError("gait");
    for(int t=8;t<16;t++)m.update(t,0,true,1,false,22);
    if(m.strike!=1||m.crouch!=1||m.backClearance(0)<neutral+.19f)throw new AssertionError("strike clearance");
    for(int t=16;t<25;t++)m.update(t,0,false,0,true,22);
    if(m.airborne!=1||m.sweep(1,0,0,0,true)==m.sweep(1,0,1,0,true))throw new AssertionError("jump vs flight");
    System.out.println("Idle, walking, crouch, combat, jump blend and clearance invariants passed");
  }
}
