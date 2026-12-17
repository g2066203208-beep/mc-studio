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
 private EmptyCagePlot(){}
}
