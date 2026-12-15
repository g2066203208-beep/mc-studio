package dev.realwalkers.city;

/** One immutable route decision per squad, with formation offsets per follower. */
public final class RoadPatrolFormation {
    public record Plan(int direction,double leaderZ,double end,boolean narrow,boolean holdLeader){}
    public record Slot(double xOffset,double z,double speed){}
    private RoadPatrolFormation(){}
    public static Plan plan(double leader,double start,double end,boolean routeNarrow,double... followers){
        int dir=end<start?-1:1;
        boolean narrow=Math.min(Math.abs(leader-start),Math.abs(leader-end))<12
            ||routeNarrow;
        boolean hold=false;
        for(double z:followers)if((leader-z)*dir>9)hold=true;
        return new Plan(dir,leader,end,narrow,hold);
    }
    public static Slot slot(Plan plan,int follower,double actual){
        if(follower<0||follower>1)throw new IllegalArgumentException("two follower slots");
        double behind=plan.narrow()?2.1+2.1*follower:2.5+.9*follower;
        double z=plan.leaderZ()-plan.direction()*behind;
        double drop=(z-actual)*plan.direction();
        return new Slot(plan.narrow()?0:(follower==0?-.72:.72),z+(Math.max(0,Math.min(2,drop))*.3)*plan.direction(),
            drop>3?1.13:drop>1.2?1.04:drop>.25?.89:.0);
    }
}
