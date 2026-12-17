package dev.realwalkers.territory;

import java.util.*;
import java.util.function.*;
import net.minecraft.world.level.ChunkPos;

/** Chunk-scale shore/edge fitting. Fresh claims can trim, while legacy claims only grow into allowed land. */
public final class TerrainClaimShape {
    private static final int MIN=500,MAX=600;
    private static final int[] DX={1,0,-1,0},DZ={0,1,0,-1};
    private TerrainClaimShape(){}

    public static Set<Long> fit(TerritoryHundredPlan.Claim area,long seed,Set<Long> protectedCells,
                               LongPredicate available,ToIntFunction<ChunkPos> badGround){
        var land=footprint(area);
        if(!land.containsAll(protectedCells)||!budget(land)||!connected(land))return Set.of();
        // Exact irregular outlines are already live. Nothing but the additive pass can touch these.
        if(!area.footprint().isEmpty()&&(land.size()!=(long)area.width()*area.depth()
            ||land.stream().anyMatch(k->outsideNominal(k,area))))
            return polishExisting(land,available);
        if(!holeFree(land))return Set.of();

        int cx=area.centerX()>>4,cz=area.centerZ()>>4;
        int target=Math.min(land.size(),Math.max(MIN+Math.floorMod(hash(seed+area.banner()*37L),38),protectedCells.size()+80));
        var ranks=new HashMap<Long,Long>();
        while(land.size()>target){
            var rim=new TreeSet<Long>();
            for(long k:land){
                int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
                if(degree(k,land)==4||protectedCells.contains(k)||
                   Math.abs(x-cx)<=7&&Math.abs(z-cz)<=7)continue;
                rim.add(k);
            }
            var candidates=new ArrayList<Edit>();
            for(long k:rim){
                long rating=ranks.computeIfAbsent(k,id->rank(id,cx,cz,seed,area.banner(),badGround));
                addTrim(candidates,land,k,k,rating);
                if(land.size()>target+1){
                    for(int i=0;i<4;i++){
                        long q=neighbor(k,i);
                        if(q<=k||!rim.contains(q))continue;
                        long other=ranks.computeIfAbsent(q,id->rank(id,cx,cz,seed,area.banner(),badGround));
                        addTrim(candidates,land,k,q,(rating+other)/2L);
                    }
                }
            }
            candidates.sort(Edit.ORDER);
            boolean changed=false;
            for(var edit:candidates){
                land.remove(edit.a());land.remove(edit.b());
                // Each removed cell touched the old exterior. Thus no enclosed void can be opened.
                if(connected(land)){changed=true;break;}
                land.add(edit.a());land.add(edit.b());
            }
            if(!changed)break;
        }
        return budget(land)&&land.containsAll(protectedCells)&&connected(land)&&holeFree(land)?Set.copyOf(land):Set.of();
    }

    /** Return a complete replacement footprint. Callers must still atomically ensure each addition is unclaimed. */
    public static Set<Long> polishExisting(TerritoryHundredPlan.Claim claim,LongPredicate available){
        return polishExisting(footprint(claim),available);
    }
    public static Set<Long> polishExisting(Set<Long> original,LongPredicate available){
        var land=new HashSet<>(original);
        if(!budget(land)||!connected(land))return Set.copyOf(original);
        var allowed=new HashMap<Long,Boolean>();
        LongPredicate canAdd=k->allowed.computeIfAbsent(k,key->available.test(key));
        var cavities=holes(land);
        // An old enclosed void can only be repaired if all its cells are truly free and fit the budget.
        if(land.size()+cavities.size()>MAX||cavities.stream().anyMatch(k->!canAdd.test(k)))return Set.copyOf(original);
        land.addAll(cavities);

        while(land.size()<MAX){
            var border=new TreeSet<Long>();
            for(long k:land)for(int i=0;i<4;i++){
                long q=neighbor(k,i);
                if(!land.contains(q)&&canAdd.test(q))border.add(q);
            }
            var edits=new ArrayList<Edit>();
            for(long k:border){
                addFill(edits,land,k,k);
                if(land.size()>MAX-2)continue;
                for(int i=0;i<4;i++){
                    long q=neighbor(k,i);
                    if(land.contains(q)||q<k&&border.contains(q)||!canAdd.test(q))continue;
                    addFill(edits,land,k,q);
                }
            }
            edits.sort(Edit.ORDER);
            boolean changed=false;
            for(var edit:edits){
                land.add(edit.a());land.add(edit.b());
                var enclosed=holes(land);
                if(enclosed.isEmpty()){changed=true;break;}
                // Simultaneously close a free one-/two-tile notch instead of leaving a sealed pinhole.
                int complete=land.size()+enclosed.size();
                if(complete<=MAX&&enclosed.size()<=2&&enclosed.stream().allMatch(canAdd::test)){
                    land.addAll(enclosed);changed=true;break;
                }
                land.remove(edit.a());land.remove(edit.b());
            }
            if(!changed)break;
        }
        return budget(land)&&land.containsAll(original)&&connected(land)&&holeFree(land)?Set.copyOf(land):Set.copyOf(original);
    }

    private record Edit(long a,long b,long score){
        static final Comparator<Edit> ORDER=Comparator.comparingLong(Edit::score).reversed()
            .thenComparingLong(Edit::a).thenComparingLong(Edit::b);
    }
    private static void addTrim(List<Edit> out,Set<Long> land,long a,long b,long terrain){
        int before=localDefects(land,a,b);
        int perimeter=2*degree(a,land)-4;
        land.remove(a);
        if(b!=a){perimeter+=2*degree(b,land)-4;land.remove(b);}
        int delta=localDefects(land,a,b)-before;
        land.add(a);land.add(b);
        if(delta>0)return; // Never create thin spurs or one-chunk-wide cuts from a good fresh rectangle.
        out.add(new Edit(a,b,terrain-96_000L*delta-8_000L*perimeter));
    }
    private static void addFill(List<Edit> out,Set<Long> land,long a,long b){
        int before=localDefects(land,a,b);
        int perimeter=4-2*degree(a,land);
        land.add(a);
        if(b!=a){perimeter+=4-2*degree(b,land);land.add(b);}
        int improvement=before-localDefects(land,a,b);
        land.remove(a);land.remove(b);
        // A two-cell patch can widen a one-cell spur without making a new narrow finger.
        int score=improvement*16-5*perimeter-(b==a?0:2);
        if(improvement>0&&score>0)out.add(new Edit(a,b,score));
    }
    private static int localDefects(Set<Long> land,long a,long b){
        int ax=ChunkPos.getX(a),az=ChunkPos.getZ(a),bx=ChunkPos.getX(b),bz=ChunkPos.getZ(b);
        int score=0;
        for(int z=Math.min(az,bz)-1;z<=Math.max(az,bz)+1;z++)
            for(int x=Math.min(ax,bx)-1;x<=Math.max(ax,bx)+1;x++)score+=defect(land,x,z);
        return score;
    }
    private static int defect(Set<Long> land,int x,int z){
        boolean n=has(land,x,z-1),s=has(land,x,z+1),w=has(land,x-1,z),e=has(land,x+1,z);
        int d=(n?1:0)+(s?1:0)+(w?1:0)+(e?1:0);
        if(!has(land,x,z)){
            if(d>=3)return d==4?32:20;
            // Opposite walls are a one-wide inlet. Adjacent walls alone are a normal corner.
            return n&&s||e&&w?14:0;
        }
        if(d<2)return 32;
        if(n&&e&&has(land,x+1,z-1)||e&&s&&has(land,x+1,z+1)||
           s&&w&&has(land,x-1,z+1)||w&&n&&has(land,x-1,z-1))return 0;
        return 18; // A valid wide tile participates in a complete 2x2 block.
    }
    public static int boundaryDefects(Set<Long> land){
        var candidates=new HashSet<Long>();
        for(long k:land){
            int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)candidates.add(key(x+dx,z+dz));
        }
        return candidates.stream().mapToInt(k->defect(land,ChunkPos.getX(k),ChunkPos.getZ(k))).sum();
    }
    private static long rank(long k,int cx,int cz,long seed,int banner,ToIntFunction<ChunkPos> ground){
        int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
        long tie=Math.floorMod(hash(seed^k^(long)banner*0x9E3779B97F4A7C15L),256);
        return 4096L*Math.clamp(ground.applyAsInt(new ChunkPos(x,z)),0,999)+
            384L*(Math.abs(x-cx)+Math.abs(z-cz))+tie;
    }
    private static boolean outsideNominal(long k,TerritoryHundredPlan.Claim area){
        int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
        return x<area.minX()||x>area.maxX()||z<area.minZ()||z>area.maxZ();
    }
    private static boolean budget(Set<Long> cells){return cells.size()>=MIN&&cells.size()<=MAX;}
    private static long key(int x,int z){return ChunkPos.asLong(x,z);}
    private static boolean has(Set<Long> cells,int x,int z){return cells.contains(key(x,z));}
    private static long neighbor(long k,int i){return key(ChunkPos.getX(k)+DX[i],ChunkPos.getZ(k)+DZ[i]);}
    private static int degree(long k,Set<Long> land){
        int count=0;
        for(int i=0;i<4;i++)if(land.contains(neighbor(k,i)))count++;
        return count;
    }
    private static HashSet<Long> footprint(TerritoryHundredPlan.Claim area){
        if(!area.footprint().isEmpty())return new HashSet<>(area.footprint());
        var cells=new HashSet<Long>();
        if(area.width()<1||area.depth()<1||(long)area.width()*area.depth()>MAX)return cells;
        for(int dz=0;dz<area.depth();dz++)for(int dx=0;dx<area.width();dx++)
            cells.add(key(area.minX()+dx,area.minZ()+dz));
        return cells;
    }
    public static boolean connected(Set<Long> cells){
        if(cells.isEmpty())return false;
        var seen=new HashSet<Long>();var queue=new ArrayDeque<Long>();long start=cells.iterator().next();
        seen.add(start);queue.add(start);
        while(!queue.isEmpty()){
            long k=queue.remove();
            for(int i=0;i<4;i++){
                long q=neighbor(k,i);
                if(cells.contains(q)&&seen.add(q))queue.add(q);
            }
        }
        return seen.size()==cells.size();
    }
    public static boolean holeFree(Set<Long> cells){return !cells.isEmpty()&&holes(cells).isEmpty();}
    private static Set<Long> holes(Set<Long> land){
        if(land.isEmpty())return Set.of();
        int minX=Integer.MAX_VALUE,minZ=minX,maxX=Integer.MIN_VALUE,maxZ=maxX;
        for(long k:land){
            int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
            minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
        }
        // For a connected n-cell claim, the width and depth can never exceed n.
        if((long)maxX-minX>land.size()||(long)maxZ-minZ>land.size())return Set.of(key(minX,minZ));
        minX--;minZ--;maxX++;maxZ++;
        int w=maxX-minX+1,h=maxZ-minZ+1;
        var solid=new BitSet(w*h);var outside=new BitSet(w*h);
        for(long k:land)solid.set((ChunkPos.getZ(k)-minZ)*w+ChunkPos.getX(k)-minX);
        int[] queue=new int[w*h];int tail=1;outside.set(0);
        for(int i=0;i<tail;i++){
            int at=queue[i],x=at%w,z=at/w;
            for(int d=0;d<4;d++){
                int nx=x+DX[d],nz=z+DZ[d];if(nx<0||nz<0||nx>=w||nz>=h)continue;
                int next=nz*w+nx;if(solid.get(next)||outside.get(next))continue;
                outside.set(next);queue[tail++]=next;
            }
        }
        var cavities=new HashSet<Long>();
        outside.or(solid);
        for(int i=outside.nextClearBit(0);i<w*h;i=outside.nextClearBit(i+1))cavities.add(key(minX+i%w,minZ+i/w));
        return cavities;
    }
    private static long hash(long x){
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;x=(x^(x>>>27))*0x94d049bb133111ebL;return x^(x>>>31);
    }
}
