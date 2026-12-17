package dev.realwalkers;

/** Evidence, not quest order, drives access to the next chapter. */
public final class EmptyCagePlot {
 public static final int SEAL=1,MANIFEST=2,TESTIMONY=4,BANK_LEDGER=8,BANK_ECHO=16,CLOSED=32;
 public static final int TRAIN=SEAL|MANIFEST|TESTIMONY;
 public static int record(int previous,int clue){
  return switch(clue){
   case SEAL,MANIFEST,TESTIMONY->previous|clue;
   case BANK_LEDGER,BANK_ECHO->readyForBank(previous)?previous|clue:previous;
   case CLOSED->(previous&(TRAIN|BANK_LEDGER|BANK_ECHO))==(TRAIN|BANK_LEDGER|BANK_ECHO)?previous|CLOSED:previous;
   default->previous;
  };
 }
 public static boolean readyForBank(int proof){return (proof&TRAIN)==TRAIN;}
 public static java.util.List<String> publicNotice(boolean bankKnown){
  String identity="姓名：？（不明）\n外貌：？（不明）\n身份：？（不明）\n人数：？（不明）\n行踪：？（不明）";
  String links="在查卷宗：空笼列车"+(bankKnown?"、空白金库":"")+"。没有可公开的个人身份。";
  return java.util.List.of("断角会\n机械城悬赏告示\n\n"+identity,links);
 }
 public static String distantView(double distance,double facing,boolean headVisible,boolean bodyVisible){
  if(!Double.isFinite(distance)||!Double.isFinite(facing)||distance<14||distance>42||!bodyVisible)return "";
  if(facing<=-.46)return "BACK";
  if(Math.abs(facing)<=.32)return "SIDE";
  return !headVisible?"OBSCURED":"";
 }
 private EmptyCagePlot(){}
}
