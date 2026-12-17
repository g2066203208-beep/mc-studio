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
  for(boolean bank:new boolean[]{false,true}){
   var all=String.join("\n",publicNotice(bank));
   for(String field:new String[]{"姓名","外貌","身份","人数","行踪"})check(all.contains(field+"：？（不明）"));
   for(String name:new String[]{"岑砺","荷锈","乌汀","温棠"})check(!all.contains(name));
   check(all.contains("空白金库")==bank);
  }
  check(distantView(25,-1,true,true).equals("BACK"));
  check(distantView(25,0,true,true).equals("SIDE"));
  check(distantView(25,1,false,true).equals("OBSCURED"));
  check(distantView(25,1,true,true).isEmpty());
  check(distantView(25,-1,false,false).isEmpty());
  check(distantView(13,0,true,true).isEmpty());
  check(distantView(43,0,true,true).isEmpty());
  check(distantView(Double.NaN,0,true,true).isEmpty());
  System.out.println("GODONE_EMPTY_CAGE_PASS assertions="+count);
 }
}
