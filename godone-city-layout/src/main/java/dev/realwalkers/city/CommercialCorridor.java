package dev.realwalkers.city;

import java.util.*;
import java.util.function.Function;

/** Budgeted continent-scale search. Output is scouting waypoints, never a construction alignment. */
public final class CommercialCorridor {
    private CommercialCorridor() {}
    public enum State { FOUND, NO_DRY_CORRIDOR, BUDGET }
    public record Result(State state,List<CityPlanner.Point> points,int probed){
        public Result{points=List.copyOf(points);}
    }
    public record ClassifiedSpan(CityPlanner.Point from, CityPlanner.Point to, CityTerrainRecognition.Passage treatment){}
    public record Sample(int surfaceY,boolean water,boolean woods){}
    private record Node(CityPlanner.Point p,long g,long score) {}
    private static final int[][] DIRS={{1,0},{0,1},{-1,0},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};

    public static Result scout(CityPlanner.Point first,CityPlanner.Point last,int width,int limit,
                              Function<CityPlanner.Point,Sample> source){
        return scout(first,last,width,limit,source,false);
    }
    public static Result scout(CityPlanner.Point first,CityPlanner.Point last,int width,int limit,
                              Function<CityPlanner.Point,Sample> source,boolean recognizeStructures){
        if(width<8||width>192||limit<32||limit>50_000)throw new IllegalArgumentException("invalid reconnaissance bounds");
        final int stride=8;
        var a=round(first,stride);var b=round(last,stride);
        int left=Math.min(a.x(),b.x())-width,right=Math.max(a.x(),b.x())+width;
        int top=Math.min(a.z(),b.z())-width,bottom=Math.max(a.z(),b.z())+width;
        var samples=new HashMap<CityPlanner.Point,Optional<Sample>>();
        Function<CityPlanner.Point,Sample> grab=p->{
            if(!samples.containsKey(p)&&samples.size()>=limit)return null;
            return samples.computeIfAbsent(p,x->Optional.ofNullable(source.apply(x))).orElse(null);
        };
        Comparator<Node> priority=Comparator.comparingLong(Node::score).thenComparingLong(Node::g)
            .thenComparingInt(n->n.p().x()).thenComparingInt(n->n.p().z());
        var queue=new PriorityQueue<Node>(priority);
        var prev=new HashMap<CityPlanner.Point,CityPlanner.Point>();var best=new HashMap<CityPlanner.Point,Long>();
        // The first/last lattice cells are tied to their real exits by an intermediate sample.
        // If a gate rounds into water, a neighboring lattice cell may be used instead.
        var goal=new HashSet<CityPlanner.Point>();
        for(int dx=-stride;dx<=stride;dx+=stride)for(int dz=-stride;dz<=stride;dz+=stride){
            var begin=new CityPlanner.Point(a.x()+dx,a.z()+dz);
            var end=new CityPlanner.Point(b.x()+dx,b.z()+dz);
            if(passable(grab.apply(begin))&&passable(grab.apply(mid(first,begin)))){
                long g=flat(first,begin);best.put(begin,g);queue.add(new Node(begin,g,g+flat(begin,last)));
            }
            if(passable(grab.apply(end))&&passable(grab.apply(mid(last,end))))goal.add(end);
        }
        while(!queue.isEmpty()){
            var n=queue.remove();var p=n.p();
            if(n.g()!=best.getOrDefault(p,Long.MAX_VALUE))continue;
            if(goal.contains(p)){
                var path=new ArrayList<CityPlanner.Point>();
                for(var q=p;q!=null;q=prev.get(q))path.add(q);
                Collections.reverse(path);
                if(!path.getFirst().equals(first))path.addFirst(first);
                if(!path.getLast().equals(last))path.addLast(last);
                return new Result(State.FOUND,path,samples.size());
            }
            if(samples.size()>=limit)break;
            var origin=grab.apply(p);
            for(var d:DIRS){
                var q=new CityPlanner.Point(p.x()+d[0]*stride,p.z()+d[1]*stride);
                if(q.x()<left||q.x()>right||q.z()<top||q.z()>bottom)continue;
                var u=grab.apply(q);var m=grab.apply(mid(p,q));
                var via=recognizeStructures?CityTerrainRecognition.passage(origin,m,u):null;
                // A river crossing may contain a full lattice point under water.
                // Only bridge to a verified dry bank, never use a water node as a road junction.
                if(recognizeStructures&&d[0]*d[1]==0&&u!=null&&u.water()){
                    var bank=new CityPlanner.Point(p.x()+2*d[0]*stride,p.z()+2*d[1]*stride);
                    if(bank.x()>=left&&bank.x()<=right&&bank.z()>=top&&bank.z()<=bottom
                        &&boundedBridge(p,bank,grab)){
                        long crossing=n.g()+flat(p,bank)+1180+18L*Math.abs(origin.surfaceY()-grab.apply(bank).surfaceY());
                        if(crossing<best.getOrDefault(bank,Long.MAX_VALUE)){
                            best.put(bank,crossing);prev.put(bank,p);
                            queue.add(new Node(bank,crossing,crossing+flat(bank,last)));
                        }
                    }
                }
                if(!passable(u)||m==null||(!recognizeStructures&&!passable(m)))continue;
                if(recognizeStructures&&(via==CityTerrainRecognition.Passage.UNSURVEYED||via==CityTerrainRecognition.Passage.RECHECK_GRADE))continue;
                int rise1=Math.abs(origin.surfaceY()-m.surfaceY()),rise2=Math.abs(u.surfaceY()-m.surfaceY());
                if(!recognizeStructures&&(rise1>16||rise2>16))continue;
                long structure=via==CityTerrainRecognition.Passage.BRIDGE_CANDIDATE?540:
                    via==CityTerrainRecognition.Passage.TUNNEL_CANDIDATE?680:0;
                long g=n.g()+flat(p,q)+18L*(structure>0?Math.abs(origin.surfaceY()-u.surfaceY()):rise1+rise2)+(m.woods()||u.woods()?160:0)+structure;
                if(g>=best.getOrDefault(q,Long.MAX_VALUE))continue;
                best.put(q,g);prev.put(q,p);queue.add(new Node(q,g,g+flat(q,last)));
            }
        }
        return new Result(samples.size()>=limit?State.BUDGET:State.NO_DRY_CORRIDOR,List.of(),samples.size());
    }
    public static List<ClassifiedSpan> describe(Result result,Function<CityPlanner.Point,Sample> source){
        var out=new ArrayList<ClassifiedSpan>();var points=result.points();
        for(int i=1;i<points.size();i++){
            var a=points.get(i-1);var b=points.get(i);
            boolean longSpan=Math.max(Math.abs(a.x()-b.x()),Math.abs(a.z()-b.z()))==16;
            var treatment=longSpan&&boundedBridge(a,b,source)?CityTerrainRecognition.Passage.BRIDGE_CANDIDATE:
                CityTerrainRecognition.passage(source.apply(a),source.apply(mid(a,b)),source.apply(b));
            out.add(new ClassifiedSpan(a,b,treatment));
        }
        return List.copyOf(out);
    }
    private static boolean boundedBridge(CityPlanner.Point a,CityPlanner.Point b,Function<CityPlanner.Point,Sample> samples){
        int dx=b.x()-a.x(),dz=b.z()-a.z();
        if(dx*dz!=0||Math.abs(dx)+Math.abs(dz)!=16)return false;
        var start=samples.apply(a);var finish=samples.apply(b);
        if(!passable(start)||!passable(finish)||Math.abs(start.surfaceY()-finish.surfaceY())>14)return false;
        int first=0,last=0,wet=0;
        for(int i=1;i<8;i++){
            var q=samples.apply(new CityPlanner.Point(a.x()+dx*i/8,a.z()+dz*i/8));
            if(q==null)return false;
            if(q.water()){
                if(wet==0)first=i;
                last=i;wet++;
                if(Math.min(start.surfaceY(),finish.surfaceY())+12<q.surfaceY())return false;
            }else if(Math.abs(q.surfaceY()-Math.round(start.surfaceY()+(finish.surfaceY()-start.surfaceY())*i/8.0))>16)return false;
        }
        // Single connected river reach; keep the span bounded instead of spanning a sea.
        return first<=4&&last>=4&&wet>=2&&last-first+1==wet&&wet<=6;
    }
    private static boolean passable(Sample q){return q!=null&&!q.water();}
    private static CityPlanner.Point round(CityPlanner.Point p,int step){
        return new CityPlanner.Point(Math.floorDiv(p.x()+step/2,step)*step,Math.floorDiv(p.z()+step/2,step)*step);
    }
    private static CityPlanner.Point mid(CityPlanner.Point a,CityPlanner.Point b){
        return new CityPlanner.Point(a.x()+(b.x()-a.x())/2,a.z()+(b.z()-a.z())/2);
    }
    private static long flat(CityPlanner.Point a,CityPlanner.Point b){
        return Math.round(Math.hypot((long)a.x()-b.x(),(long)a.z()-b.z())*10);
    }
}
