package dev.realwalkers;
import java.util.*;
/** Room quality rules. Only observed blocks/paths supplied by the engine can satisfy them. */
public final class HouseInspectionRules{
 public enum Use{HOME,INN}
 public record Survey(int area,int covered,int illuminated,int beds,int storage,int doors,boolean escape,boolean bounded,boolean hazard){}
 public static List<String> defects(Use use,Survey x){
  var bad=new ArrayList<String>();
  if(!x.bounded)bad.add("房间越过区块或敞开，未能圈定");
  if(x.area<(use==Use.INN?9:8))bad.add("室内可走面积不足");
  if(x.covered<x.area)bad.add("屋顶不完整");
  if(x.area>0&&x.illuminated*100L<x.area*(use==Use.INN?85L:70L))bad.add("夜间照明不足");
  if(x.doors==0||!x.escape)bad.add("没有可通往室外的门路");
  if(x.beds<1)bad.add("缺能走到的床位");
  if(use==Use.INN&&x.storage<1)bad.add("旅馆客房缺储物");
  if(x.hazard)bad.add("通道可接触积水或危险方块");
  return List.copyOf(bad);
 }
 public static boolean usableDoor(boolean hands,boolean lower,boolean alignedUpper){return hands&&lower&&alignedUpper;}
 public static boolean doorAxis(boolean x,int dx,int dy,int dz){
  return dy==0&&(x?Math.abs(dx)==1&&dz==0:Math.abs(dz)==1&&dx==0);
 }
 private HouseInspectionRules(){}
}
