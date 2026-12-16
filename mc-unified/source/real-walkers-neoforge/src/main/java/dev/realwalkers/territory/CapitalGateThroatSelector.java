package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.CapitalCarriageRoutes.*;

/** Selects a local, reversible gate throat correction. Does not write blocks or load chunks. */
public final class CapitalGateThroatSelector {
    private CapitalGateThroatSelector(){}
    private static final int[] DX={1,0,-1,0}, DZ={0,1,0,-1};
    public record Column(int floorPrice,List<String> headroom,boolean protectedColumn) {
        public Column{headroom=List.copyOf(headroom);}
    }
    @FunctionalInterface public interface Columns {Column at(int x,int z);}
    public record Edit(Point at,int heightAboveRoad,String expectedBlock){}
    public record Fix(Gate correctedGate,List<Edit> edits,Track checkedTrack){
        public Fix{edits=List.copyOf(edits);}
    }
    private record Blocker(Point point,int along,Column column){}
    /**
     * Try existing route first. Otherwise shift center at most three blocks. Only a pair of mirror-position
     * gate-generated pier profiles on one throat edge is eligible (max eight block edits).
     */
    public static Optional<Fix> select(Gate original,Point market,Ground installed,Columns read,
              List<String> replaceablePierProfile,int straightHalf,int turningHalf){
        if(straightHalf!=3||turningHalf!=4||replaceablePierProfile.size()!=4)return Optional.empty();
        var current=network(List.of(original),market,installed,straightHalf,turningHalf);
        if(current.fullNetwork())return Optional.of(new Fix(original,List.of(),current.joins().getFirst().route()));
        int forwardX=DX[original.inward()],forwardZ=DZ[original.inward()],rightX=-forwardZ,rightZ=forwardX;
        for(int offset:new int[]{0,-1,1,-2,2,-3,3}){
            var declared=original.stop();var center=new Point(declared.x()+rightX*offset,declared.z()+rightZ*offset);
            var blockers=new LinkedHashMap<Point,Blocker>();
            boolean okay=true;
            scan: for(int along=-10;along<=10;along++)for(int side=-straightHalf;side<=straightHalf;side++){
                int x=center.x()+forwardX*along+rightX*side,z=center.z()+forwardZ*along+rightZ*side;
                if(installed.price(x,z)>0)continue;
                var c=read.at(x,z);
                if(c==null||c.floorPrice<=0||c.protectedColumn||Math.abs(side)!=straightHalf||
                    Math.abs(along)!=turningHalf||!replaceablePierProfile.equals(c.headroom)){
                    okay=false;break scan;
                }
                Point point=new Point(x,z);
                blockers.put(point,new Blocker(point,along,c));
            }
            if(!okay)continue;
            var shifted=new Gate(original.id(),center,original.inward());
            if(blockers.isEmpty()){
                var existing=network(List.of(shifted),market,installed,straightHalf,turningHalf);
                if(existing.fullNetwork())return Optional.of(new Fix(shifted,List.of(),existing.joins().getFirst().route()));
                continue;
            }
            if(blockers.size()!=2)continue;
            var two=new ArrayList<>(blockers.values());
            if(two.get(0).along!=-two.get(1).along)continue;
            int lateral0=(two.get(0).point.x()-center.x())*rightX+(two.get(0).point.z()-center.z())*rightZ;
            int lateral1=(two.get(1).point.x()-center.x())*rightX+(two.get(1).point.z()-center.z())*rightZ;
            if(lateral0!=lateral1)continue;
            var corrected=new Gate(original.id(),center,original.inward());
            Ground adjusted=(x,z)->{
                var b=blockers.get(new Point(x,z));
                return b==null?installed.price(x,z):b.column.floorPrice;
            };
            var full=network(List.of(corrected),market,adjusted,straightHalf,turningHalf);
            if(!full.fullNetwork())continue;
            var route=full.joins().getFirst().route();
            var edits=new ArrayList<Edit>(8);
            for(var b:blockers.values())for(int y=1;y<=4;y++)edits.add(new Edit(b.point,y,b.column.headroom.get(y-1)));
            return Optional.of(new Fix(corrected,edits,route));
        }
        return Optional.empty();
    }
}
