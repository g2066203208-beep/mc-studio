package dev.realwalkers.territory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Longitudinal grade and an 11-column continuous bench. No world writes or chunk loading. */
public final class NaturalRoadGrade {
    public static final int WIDTH=11, MAX_SECTIONS=4096, MAX_EARTHWORK=16, MAX_SPACING=32;
    private static final long INF=Long.MAX_VALUE;
    private NaturalRoadGrade() {}

    public enum Surface { DRY, WATER, ICE, FOREIGN, UNLOADED }
    public enum Failure { NONE, INVALID_INPUT, OBSTRUCTED, EARTHWORK_LIMIT, GRADE_LIMIT }

    /**
     * The adapter must derive per-column cut/fill limits from the REAL swept volume:
     * no foundations, water, ice or foreign blocks above/below the sampled surface,
     * supported fill and actual vehicle headroom at all allowed elevations.
     */
    public record Column(int groundY, Surface surface, int maxCut, int maxFill) {
        public static Column dry(int groundY) {
            return new Column(groundY,Surface.DRY,MAX_EARTHWORK,MAX_EARTHWORK);
        }
    }
    /** One consecutive station, columns ordered left edge to right edge. A pin locks junction height. */
    public record Section(List<Column> columns, Integer pinnedY) {
        public Section {
            columns=columns==null?null:Collections.unmodifiableList(new ArrayList<>(columns));
        }
        public static Section unpinned(List<Column> columns){return new Section(columns,null);}
    }
    /**
     * changeSpacing is distance in edges between any two grade-change edges.
     * At 3, two consecutive flat edges must separate changes, in either direction.
     */
    public record Options(int maxCut,int maxFill,int changeSpacing,int cutWeight,int fillWeight,int changeWeight,
                          int minY,int maxY) {
        public static final Options DEFAULT=new Options(2,2,3,3,2,2,-64,319);
        boolean valid(){
            return maxCut>=0&&maxCut<=MAX_EARTHWORK&&maxFill>=0&&maxFill<=MAX_EARTHWORK
                &&changeSpacing>=1&&changeSpacing<=MAX_SPACING&&cutWeight>=1&&cutWeight<=128
                &&fillWeight>=1&&fillWeight<=128&&changeWeight>=0&&changeWeight<=128&&minY<=maxY;
        }
    }
    public record Station(int index, int floorY, int deepestCut, int highestFill, int cutBlocks, int fillBlocks){}
    public record Plan(List<Station> stations, long cutBlocks, long fillBlocks, int gradeChanges, long score) {
        public Plan { stations=List.copyOf(stations); }
        public int floorAt(int station){return stations.get(station).floorY();}
    }
    public record Result(Plan plan, Failure failure, int section, int column) {
        public boolean feasible(){ return plan!=null; }
        private static Result reject(Failure failure,int section,int col){return new Result(null,failure,section,col);}
    }
    private record Row(int low,int high) {
        int size(){return high-low+1;}
    }

    public static Result solve(List<Section> sections){return solve(sections,Options.DEFAULT);}

    public static Result solve(List<Section> sections, Options options) {
        if(options==null||!options.valid()||sections==null||sections.isEmpty()||sections.size()>MAX_SECTIONS)
            return Result.reject(Failure.INVALID_INPUT,-1,-1);
        var bounds=new Row[sections.size()];
        for(int i=0;i<sections.size();i++){
            var section=sections.get(i);
            if(section==null||section.columns==null||section.columns.size()!=WIDTH)
                return Result.reject(Failure.INVALID_INPUT,i,-1);
            long low=options.minY, high=options.maxY;
            for(int j=0;j<WIDTH;j++){
                var c=section.columns.get(j);
                if(c==null||c.surface==null||c.maxCut<0||c.maxFill<0||
                        c.maxCut>MAX_EARTHWORK||c.maxFill>MAX_EARTHWORK)
                    return Result.reject(Failure.INVALID_INPUT,i,j);
                if(c.surface!=Surface.DRY)return Result.reject(Failure.OBSTRUCTED,i,j);
                low=Math.max(low,(long)c.groundY-Math.min(options.maxCut,c.maxCut));
                high=Math.min(high,(long)c.groundY+Math.min(options.maxFill,c.maxFill));
            }
            if(section.pinnedY!=null){low=Math.max(low,section.pinnedY);high=Math.min(high,section.pinnedY);}
            if(low>high)return Result.reject(Failure.EARTHWORK_LIMIT,i,-1);
            bounds[i]=new Row((int)low,(int)high);
        }
        int spacing=options.changeSpacing;
        int[][] prevIndex=new int[sections.size()][];
        long[] last=null;
        for(int i=0;i<sections.size();i++){
            var b=bounds[i];var now=new long[b.size()*spacing];Arrays.fill(now,INF);
            var prev=new int[now.length];Arrays.fill(prev,-1);prevIndex[i]=prev;
            long[] earth=new long[b.size()];
            for(int k=0;k<b.size();k++)earth[k]=earthCost(sections.get(i),b.low+k,options);
            if(i==0) {
                for(int k=0;k<b.size();k++)now[k*spacing]=earth[k];
            }else{
                var older=bounds[i-1];
                for(int index=0;index<last.length;index++){
                    if(last[index]==INF)continue;
                    int h=older.low+index/spacing, cooldown=index%spacing;
                    for(int diff=-1;diff<=1;diff++){
                        if(diff!=0&&cooldown!=0)continue;
                        long target=(long)h+diff;
                        if(target<b.low||target>b.high)continue;
                        int t=(int)(target-b.low);
                        int nextCooldown=(diff==0)?Math.max(0,cooldown-1):spacing-1;
                        int key=t*spacing+nextCooldown;
                        long score=last[index]+earth[t]+(diff==0?0:options.changeWeight);
                        // Fixed ascending predecessor iteration + first winner, avoids hash-dependent ties.
                        if(score<now[key]){now[key]=score;prev[key]=index;}
                    }
                }
            }
            boolean connected=false;
            for(long cost:now)if(cost!=INF){connected=true;break;}
            if(!connected)return Result.reject(Failure.GRADE_LIMIT,i,-1);
            last=now;
        }

        int best=-1;long score=INF;
        for(int k=0;k<last.length;k++)if(last[k]<score){best=k;score=last[k];}
        int[] y=new int[sections.size()];
        for(int i=y.length-1;i>=0;i--){y[i]=bounds[i].low+best/spacing;best=prevIndex[i][best];}
        long cut=0,fill=0;int changes=0;
        var stations=new ArrayList<Station>(sections.size());
        for(int i=0;i<y.length;i++){
            int cutAt=0,fillAt=0,deepest=0,highest=0;
            for(var c:sections.get(i).columns){
                int d=y[i]-c.groundY;
                if(d<0){deepest=Math.max(deepest,-d);cutAt-=d;}
                else {highest=Math.max(highest,d);fillAt+=d;}
            }
            cut+=cutAt;fill+=fillAt;if(i>0&&y[i]!=y[i-1])changes++;
            stations.add(new Station(i,y[i],deepest,highest,cutAt,fillAt));
        }
        return new Result(new Plan(stations,cut,fill,changes,score),Failure.NONE,-1,-1);
    }
    private static long earthCost(Section s,int y,Options o){
        long result=0;
        for(var c:s.columns){long d=(long)y-c.groundY;result+=d<0?-d*o.cutWeight:d*o.fillWeight;}
        return result;
    }
}
