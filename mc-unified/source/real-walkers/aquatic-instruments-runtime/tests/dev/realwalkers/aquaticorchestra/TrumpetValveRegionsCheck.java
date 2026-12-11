package dev.realwalkers.aquaticorchestra;
public final class TrumpetValveRegionsCheck{
 public static void main(String[] args){
  for(int m=1;m<8;m++){
   var a=TrumpetValveRegions.LABELS[m];int id=m;
   if(TrumpetValveRegions.mask(a[0],a[1])!=m||
       TrumpetValveRegions.PATCHES.stream().noneMatch(p->p.mask()==id))
     throw new AssertionError("Unreachable valve region "+m);
   System.out.println(TrumpetValveRegions.name(m)+" region: "+a[0]+" / "+a[1]);
  }
  if(TrumpetValveRegions.mask(0,0)!=7||TrumpetValveRegions.mask(.7,0)!=0)throw new AssertionError();
  System.out.println("Venn valve guide: all eight masks, central common region and outside clear");
 }
}
