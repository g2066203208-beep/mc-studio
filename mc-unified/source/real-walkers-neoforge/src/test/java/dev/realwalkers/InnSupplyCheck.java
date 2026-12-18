package dev.realwalkers;

public final class InnSupplyCheck{
 public static void main(String[] args){
  need(false,new int[]{2,0},new int[]{0,1},2); // no cod
  need(false,new int[]{2,1},new int[]{1,0},0); // no fuel
  need(true,new int[]{2,0},new int[]{1,0},1);
  need(true,new int[]{2,0},new int[]{2,0},2);   // one waiting plus one new
  need(false,new int[]{2,0},new int[]{3,0},3);
  need(false,new int[]{2,1},new int[]{1,1},1); // dishes share a fuel budget
  need(false,new int[]{1,0},new int[]{2,0},2); // active ticket already debited
  need(true,new int[]{2,0},new int[]{2,0},2);   // resupply restores availability
  System.out.println("INN_SUPPLY_PASS noFish noFuel pendingReserve activeDebit restock");
 }
 private static void need(boolean expected,int[] available,int[] wanted,int fuel){
  if(InnDemand.fits(available,wanted,fuel)!=expected)throw new AssertionError("Inventory admission mismatch");
 }
}
