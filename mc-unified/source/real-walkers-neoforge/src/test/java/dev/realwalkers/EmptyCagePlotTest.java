package dev.realwalkers;
import static dev.realwalkers.EmptyCagePlot.*;
public class EmptyCagePlotTest{
 static int count;
 static void check(boolean ok){count++;if(!ok)throw new AssertionError("case "+count);}
 public static void main(String[] args){
  for(int p=0;p<64;p++)for(int e=-1;e<=64;e++){
   int r=record(p,e);
   check((r&p)==p);
   check(record(r,e)==r);
   if(!readyForBank(p)&&(e==BANK_ECHO||e==BANK_LEDGER))check(r==p);
   if(e==CLOSED&&(p&CLOSED)==0)check(((r&CLOSED)!=0)==((p&31)==31));
  }
  for(int[] order:new int[][]{{1,2,4},{1,4,2},{2,1,4},{2,4,1},{4,1,2},{4,2,1}}){
   int p=0;
   for(int b:order){check(!readyForBank(p));p=record(p,b);}
   check(readyForBank(p));check(record(record(record(p,BANK_LEDGER),BANK_ECHO),CLOSED)==63);
  }
  System.out.println("GODONE_EMPTY_CAGE_PASS assertions="+count);
 }
}
