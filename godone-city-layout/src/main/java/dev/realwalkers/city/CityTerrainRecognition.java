package dev.realwalkers.city;

import java.util.HashSet;

/** Territory approval and transportation reconnaissance are separate decisions. */
public final class CityTerrainRecognition {
    public enum Passage { OPEN_GRADE, BRIDGE_CANDIDATE, TUNNEL_CANDIDATE, RECHECK_GRADE, UNSURVEYED }
    private CityTerrainRecognition(){}
    public static boolean allowsWallSurvey(CityPlanner.City own,CityPlanner.City existing){
        if(own.cells().size()<500||own.cells().size()>600)return false;
        var all=new HashSet<CityPlanner.Point>();
        for(var cell:own.cells())if(!all.add(cell.point()))return false;
        if(existing!=null&&existing.cells().stream().anyMatch(c->all.contains(c.point())))return false;
        if(!all.contains(own.anchor())||own.gate()==null||!all.contains(own.gate().point())||
            all.contains(own.gate().side().from(own.gate().point())))return false;
        return ExteriorWallModules.outline(all).map(ExteriorWallModules.Outline::hasCompleteLegalInterior).orElse(false);
    }
    /** Three coarse samples tell us what to inspect on foot, not what is safe to build. */
    public static Passage passage(CommercialCorridor.Sample a,CommercialCorridor.Sample mid,CommercialCorridor.Sample b){
        if(a==null||mid==null||b==null)return Passage.UNSURVEYED;
        int ends=Math.abs(a.surfaceY()-b.surfaceY());
        if(a.water()||b.water())return Passage.RECHECK_GRADE; // require identified banks
        if(mid.water())return ends<=14?Passage.BRIDGE_CANDIDATE:Passage.RECHECK_GRADE;
        int cover=mid.surfaceY()-Math.max(a.surfaceY(),b.surfaceY());
        if(cover>=10&&ends<=14)return Passage.TUNNEL_CANDIDATE;
        if(Math.abs(a.surfaceY()-mid.surfaceY())>16||Math.abs(b.surfaceY()-mid.surfaceY())>16)
            return Passage.RECHECK_GRADE;
        return Passage.OPEN_GRADE;
    }
}
