package dev.realwalkers.territory;

import java.util.*;
import java.util.function.Predicate;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;

/** Picks physical auxiliary openings off existing streets, through known curtain runs, never through an occupied plot. */
public final class CapitalExitPlan {
    private CapitalExitPlan(){}
    public record Exit(P opening,Side outward,P street,P outside,int floor){
        public boolean alongX(){return outward==Side.NORTH||outward==Side.SOUTH;}
        public VillageCapitalWalls.Gate gate(){return new VillageCapitalWalls.Gate(opening.x(),opening.z(),alongX());}
    }
    public static List<Exit> make(Plan plan,Set<Cell> closed,Predicate<P> wall,Predicate<P> withinWard,Cell hub,int floor){
        var result=new ArrayList<Exit>();
        for(var side:List.of(Side.NORTH,Side.SOUTH)){
            Exit best=null;int bestScore=Integer.MAX_VALUE;
            for(var row:plan.roads().values()){
                var c=row.cell();
                if(side==Side.NORTH&&c.z()>hub.z()-5||side==Side.SOUTH&&c.z()<hub.z()+5)continue;
                var start=new P(c.x()*16+8,c.z()*16+8);
                var opening=ray(start,side,wall,withinWard,closed);
                if(opening==null||opening.equals(start))continue;
                opening=offset(opening,side,2);
                var left=left(side);
                boolean straight=true;
                for(int w=-9;w<=9;w++)if(!wall.test(offset(opening,left,w))){straight=false;break;}
                if(!straight)continue;
                P end=opening;for(int i=1;i<=25&&withinWard.test(offset(opening,side,i));i++)end=offset(opening,side,i);
                if(distance(opening,end)<12)continue;
                int score=distance(start,opening)*4+Math.abs(c.x()-hub.x())*3;
                if(score<bestScore){bestScore=score;best=new Exit(opening,side,start,end,floor);}
            }
            if(best!=null)result.add(best);
        }
        return List.copyOf(result);
    }
    private static P ray(P start,Side s,Predicate<P> wall,Predicate<P> ward,Set<Cell> closed){
        var point=start;
        for(int i=1;i<=48;i++){
            point=point.step(s);
            if(!ward.test(point))return null;
            if(wall.test(point))return i<5?null:point;
            if(closed.contains(point.chunk()))return null;
        }
        return null;
    }
    static Side left(Side s){return Side.values()[(s.ordinal()+3)%4];}
    static P offset(P p,Side s,int k){return new P(p.x()+s.dx*k,p.z()+s.dz*k);}
    static int distance(P a,P b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
}
