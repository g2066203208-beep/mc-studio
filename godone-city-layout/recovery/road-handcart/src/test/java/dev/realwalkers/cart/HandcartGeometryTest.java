package dev.realwalkers.cart;
public final class HandcartGeometryTest{
    public static void main(String[] ignored){
      for(int y=-360;y<=360;y+=10)for(var m:HandcartGeometry.Mode.values()){
        var p=HandcartGeometry.target(m,2,4,y);
        assert Math.abs(Math.hypot(p.wantX()-2,p.wantZ()-4)-HandcartGeometry.STANCE)<1e-10;
        assert Math.abs(HandcartGeometry.handleSide(p.wantX(),p.wantZ(),2,4,y)-HandcartGeometry.STANCE*m.stance)<1e-10;
      }
      assert HandcartGeometry.modeSpeed(1,false,true)==.12;
      assert HandcartGeometry.modeSpeed(.9,true,true)==0;
      System.out.println("PASS opposing push/pull handles for 146 yaw/mode cases and hard speed cap");
    }
}
