package dev.realwalkers.inkpaper;
public final class PaperSkinCheck{
 public static void main(String[] args){
  for(boolean slim:new boolean[]{false,true}){
   var l=PaperSkin.layoutFor(slim);
   if(l.size()!=12||l.get(0).front().u()!=8||l.get(0).back().u()!=24||l.get(2).w()!=(slim?3:4))throw new AssertionError();
   for(var a:l)for(var f:new PaperSkin.UV[]{a.front(),a.back()})
    if(f.u()<0||f.v()<0||f.u()+f.w()>64||f.v()+f.h()>64||a.back().u()<=a.front().u())throw new AssertionError(a);
  }
  System.out.println("PaperSkinCheck: Steve and Alex, 12 panels including skin overlays, independent front/back atlas rectangles.");
 }
}
