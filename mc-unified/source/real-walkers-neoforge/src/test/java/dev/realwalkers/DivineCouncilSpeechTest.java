package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;

public final class DivineCouncilSpeechTest {
    private static DivineMeeting.Seat seat(int i){
        return new DivineMeeting.Seat(i,i==0?"angel":i==1?"dragon":"test_"+i,new DivineMeeting.Proxy(new UUID(1,i),i%2==0));
    }
    private static void need(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        var h=new BlockPos(-127,154,18);var center=DivineGallery.tableCenter(h);
        need(DivineCouncilSpeech.clockwise(h,h.north(5))==0,"north origin");
        need(DivineCouncilSpeech.clockwise(h,h.east(5))==Math.PI/2,"east clockwise");
        need(DivineCouncilSpeech.clockwise(h,h.south(5))==Math.PI,"south clockwise");
        need(DivineCouncilSpeech.clockwise(h,h.west(5))==3*Math.PI/2,"west clockwise");
        var candidates=List.of(seat(2),seat(3),seat(1),seat(0),seat(6),seat(7),seat(8),seat(19),seat(5),seat(3),seat(4),
            new DivineMeeting.Seat(4,"demon",new DivineMeeting.Proxy(new UUID(4,4),false)));
        var ordered=DivineCouncilSpeech.order(h,candidates);
        need(ordered.size()==8&&ordered.getFirst().office()==0&&ordered.getLast().office()==7,"angel first, single-table clockwise, sealed and duplicate excluded");
        double last=-1;
        for(var s:ordered.subList(1,ordered.size())){
            double now=DivineCouncilSpeech.clockwise(center,DivineGallery.mainSeat(h,s.office()));
            need(now>=last,"monotonic clockwise");last=now;
        }
        var absent=DivineCouncilSpeech.order(h,List.of(seat(3),seat(8)));
        need(absent.size()==1&&absent.getFirst().office()==3,"do not invent no-show Angel, Dragon or reserve");
        var movedAngel=new DivineMeeting.Seat(4,"angel",new DivineMeeting.Proxy(new UUID(2,4),true));
        need(DivineCouncilSpeech.order(h,List.of(seat(2),movedAngel)).getFirst().deity().equals("angel"),"chief by persisted identity, not score");
        var n=new CompoundTag();n.putBoolean("Opened",true);n.putInt("Cursor",2);
        n.putLong("Meeting",212L);n.putLong("Deadline",999L);n.putString("Line","这一席正在发言");
        UUID bubble=new UUID(0,22);n.putUUID("Bubble",bubble);
        var rows=new ListTag();
        for(var s:ordered){var r=new CompoundTag();r.putInt("Office",s.office());r.putString("Deity",s.deity());
            r.putUUID("Proxy",s.proxy().id());r.putBoolean("Player",s.proxy().player());rows.add(r);}
        n.put("Turns",rows);var copy=DivineCouncilSpeech.read(n,null).save(new CompoundTag(),null);
        need(copy.equals(n),"persist exactly one speaker/cursor/dialogue bubble and deadline");
        String clean=DivineCouncilSpeech.clean(" 甲\u202e§乙\n"+"丙".repeat(110));
        need(clean.startsWith("甲乙")&&clean.codePointCount(0,clean.length())==96,"bounded literal, format and controls removed");
        System.out.println("DIVINE_COUNCIL_SPEECH_PASS order, no duplicate/sealed/reserve, safe text, single persisted floor");
    }
}
