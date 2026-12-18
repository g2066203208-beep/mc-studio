package dev.realwalkers.worldgen;

import java.util.*;
import net.minecraft.world.level.ChunkPos;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Broad field belts share a few farm lanes, rather than giving every chunk its own grid. */
final class SpringFieldTracks {
    private static final int[] FACES={NORTH,SOUTH,WEST,EAST};
    private final Map<ChunkPos,Integer> trunks=new HashMap<>(), branches=new HashMap<>(), ports=new HashMap<>();
    private final Set<ChunkPos> yards=new HashSet<>();

    SpringFieldTracks(FoodDistrict.District district,OldTownRoadPlan town,long seed){
        var fields=district.fields();
        if(fields.isEmpty())return;
        var remaining=new HashSet<>(fields);
        for(var first:fields){
            if(!remaining.contains(first))continue;
            var component=tree(first,remaining);
            remaining.removeAll(component.keySet());
            if(component.size()<5&&!first.equals(fields.getFirst()))continue;
            var entrance=first;
            int front=first.equals(fields.getFirst())?district.fieldFront():front(town,first);
            if(front==0||!isStreet(town,entrance,front)){
                var options=component.keySet().stream().filter(q->front(town,q)!=0).toList();
                if(options.isEmpty())continue;
                entrance=options.getFirst();
                front=front(town,entrance);
            }
            ports.put(entrance,front);
            trunks.put(entrance,front);
            var routes=tree(entrance,component.keySet());
            var far=routes.keySet().stream().max(Comparator.comparingInt((ChunkPos q)->
                routes.get(q).distance).thenComparingLong(q->style(seed,q.x,q.z,0))).orElseThrow();
            mark(routes,far,trunks,false);
            yards.add(far);
            // One useful side spur per substantial parcel; no roads simply because a seam exists.
            var spur=routes.keySet().stream().filter(q->!trunks.containsKey(q))
                .filter(q->branchLength(routes,q)>=2 && branchLength(routes,q)<=4)
                .max(Comparator.comparingInt((ChunkPos q)->branchLength(routes,q))
                    .thenComparingLong(q->style(seed^0x1ac155aL,q.x,q.z,0)));
            if(component.size()>=15)spur.ifPresent(q->mark(routes,q,branches,true));
        }
    }
    private record Link(ChunkPos parent,int distance){}
    private static Map<ChunkPos,Link> tree(ChunkPos root,Set<ChunkPos> allowed){
        var result=new LinkedHashMap<ChunkPos,Link>();
        var queue=new ArrayDeque<ChunkPos>();
        result.put(root,new Link(null,0));queue.add(root);
        while(!queue.isEmpty()){
            var p=queue.remove();
            // Extend the previous direction first, keeping long lines rather than repeated zigzags.
            var last=result.get(p);
            int straight=last.parent==null?0:between(last.parent,p);
            for(int i=-1;i<FACES.length;i++){
                int face=i<0?straight:FACES[i];
                if(face==0||(i>=0&&face==straight))continue;
                var q=next(p,face);
                if(allowed.contains(q)&&!result.containsKey(q)){
                    result.put(q,new Link(p,last.distance+1));queue.add(q);
                }
            }
        }
        return result;
    }
    private int branchLength(Map<ChunkPos,Link> tree,ChunkPos q){
        int n=0;
        for(;q!=null&&!trunks.containsKey(q);q=tree.get(q).parent)n++;
        return n;
    }
    private void mark(Map<ChunkPos,Link> tree,ChunkPos q,Map<ChunkPos,Integer> lanes,boolean stopAtTrunk){
        for(var link=tree.get(q);link.parent!=null;link=tree.get(q)){
            var p=link.parent;
            lanes.merge(q,between(q,p),(a,b)->a|b);
            lanes.merge(p,between(p,q),(a,b)->a|b);
            if(stopAtTrunk&&trunks.containsKey(p))break;
            q=p;
        }
    }
    int port(ChunkPos p){return ports.getOrDefault(p,0);}
    int trunk(ChunkPos p){return trunks.getOrDefault(p,0);}
    int branch(ChunkPos p){return branches.getOrDefault(p,0);}
    private static ChunkPos next(ChunkPos p,int side){return new ChunkPos(p.x+FoodDistrict.dx(side),p.z+FoodDistrict.dz(side));}
    private static int between(ChunkPos a,ChunkPos b){return b.x>a.x?EAST:b.x<a.x?WEST:b.z>a.z?SOUTH:NORTH;}
    private static boolean isStreet(OldTownRoadPlan t,ChunkPos p,int side){var q=next(p,side);return t.road(q.x,q.z);}
    private static int front(OldTownRoadPlan t,ChunkPos p){
        for(int f:FACES)if(isStreet(t,p,f))return f;
        return 0;
    }

    // 3 = cart track, 2 = branch, 1 = foot ridge. Endpoints use a shared seam coordinate.
    byte[] surface(ChunkPos p,long seed,boolean granary,boolean workerPad){
        var cells=new byte[256];
        int shift=(int)Math.floorMod(style(seed,p.x,p.z,0),3)-1;
        int cx=8+shift,cz=granary?10:8-shift;
        for(int face:FACES){
            boolean main=(trunk(p)&face)!=0;
            if(!main&&(branch(p)&face)==0)continue;
            boolean ew=face==EAST||face==WEST;
            int hub=ew?cx:cz,end=face==WEST||face==NORTH?0:15;
            int span=Math.abs(hub-end);
            for(int i=0;i<=span;i++){
                int along=end+Integer.signum(hub-end)*i;
                int across=8+(int)Math.round(((ew?cz:cx)-8)*i/(double)span);
                int half=main?2:1;
                for(int j=-half;j<=half;j++)fill(cells,ew?along:across+j,ew?across+j:along,main?3:2);
            }
            // Make the corner a genuine turn, not two thin tracks meeting at a single block.
            int radius=main?2:1;
            for(int z=cz-radius;z<=cz+radius;z++)for(int x=cx-radius;x<=cx+radius;x++)fill(cells,x,z,main?3:2);
        }
        if(yards.contains(p))for(int z=5;z<=11;z++)for(int x=4;x<=12;x++)
            if(Math.abs(x-8)+Math.abs(z-8)<7)fill(cells,x,z,3);
        if(granary)for(int z=6;z<=10;z++)for(int x=5;x<=7;x++)fill(cells,x,z,2);
        if(workerPad)for(int z=7;z<=9;z++)for(int x=6;x<=10;x++)fill(cells,x,z,1);
        int phase=(int)Math.floorMod(seed,27);
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            int wx=p.getMinBlockX()+x,wz=p.getMinBlockZ()+z;
            int ridge=(int)Math.round(3*Math.sin((wx+phase)/29.0));
            if(Math.floorMod(wz-ridge+phase,53)<2)fill(cells,x,z,1);
        }
        return cells;
    }
    private static void fill(byte[] a,int x,int z,int rank){
        if(x>=0&&x<16&&z>=0&&z<16)a[z*16+x]=(byte)Math.max(a[z*16+x],rank);
    }
}
