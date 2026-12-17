package dev.realwalkers.territory;

import java.util.*;

/** Candidate benches for one actual blueprint footprint. The exterior landscape is never graded by this solver. */
public final class NaturalPlotEarthworks {
    private NaturalPlotEarthworks(){}
    public record Column(int x,int z,int groundY,boolean softCut,boolean dry,boolean protectedColumn){}
    public record Bench(int gradeY,int cut,int fill,int deepestCut,int deepestFill,long cost){}
    /** Ranks exact fit options by moved material and doorstep connection, rejecting unsuitable native ground. */
    public static List<Bench> rank(Collection<Column> surveyed,int entryY,int maximumEntryStep,int maximumCut,int maximumFill){
        if(surveyed.isEmpty()||maximumEntryStep<0||maximumEntryStep>3||maximumCut<0||maximumCut>6||maximumFill<0||maximumFill>6)
            return List.of();
        var unique=new HashSet<Long>();
        for(var a:surveyed){
            if(!a.dry||a.protectedColumn||!unique.add(((long)a.x<<32)^(a.z&0xffffffffL)))return List.of();
        }
        var out=new ArrayList<Bench>();
        for(int grade=entryY-maximumEntryStep;grade<=entryY+maximumEntryStep;grade++){
            int cut=0,fill=0,dc=0,df=0;boolean safe=true;
            for(var c:surveyed){
                int delta=grade-c.groundY;
                if(delta>maximumFill||delta< -maximumCut||(delta<0&&!c.softCut)){safe=false;break;}
                if(delta<0){cut-=delta;dc=Math.max(dc,-delta);}
                if(delta>0){fill+=delta;df=Math.max(df,delta);}
            }
            if(safe)out.add(new Bench(grade,cut,fill,dc,df,2L*cut+3L*fill+(long)surveyed.size()*Math.abs(entryY-grade)+4L*(dc+df)));
        }
        out.sort(Comparator.comparingLong(Bench::cost).thenComparingInt(Bench::deepestFill).thenComparingInt(Bench::gradeY));
        return List.copyOf(out);
    }
}
