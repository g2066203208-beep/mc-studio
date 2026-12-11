import dev.cloudwindow.AxisSeamGrid;
public class AxisSeamGridCheck {
 public static void main(String[] args){
  var a=new AxisSeamGrid.GridAnchor(0,74,45);
  var b=new AxisSeamGrid.GridAnchor(100,56,-91);
  var g=new AxisSeamGrid(a,b,true,0.14);
  var src=new AxisSeamGrid.Point(-0.35,79.25,46.1);
  var dst=g.map(true,src);
  assert Math.abs(dst.x()-99.65)<1e-12 && dst.y()==61.25 && Math.abs(dst.z()+89.9)<1e-12;
  var returned=g.map(false,dst);
  assert Math.abs(returned.x()-src.x())<1e-12 && returned.y()==src.y() && Math.abs(returned.z()-src.z())<1e-12;
  assert g.crossed(true,0,0.15) && g.crossed(false,100,99.85);
  assert !g.crossed(true,0,0.10) && !g.crossed(false,100,100.20);
  assert g.ownsBlock(true,-1) && !g.ownsBlock(true,0);
  assert g.ownsBlock(false,100) && !g.ownsBlock(false,99);
  var reversed=new AxisSeamGrid(a,b,false,0.14);
  assert reversed.crossed(true,0,-0.25) && reversed.crossed(false,100,100.25);
  System.out.println("grid, integer anchors, fraction preserved, forward/reverse hysteresis passed");
 }
}
