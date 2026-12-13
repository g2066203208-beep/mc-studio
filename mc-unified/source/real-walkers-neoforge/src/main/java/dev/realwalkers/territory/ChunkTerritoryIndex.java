package dev.realwalkers.territory;

import java.util.*;

public final class ChunkTerritoryIndex {
    private ChunkTerritoryIndex() {}
    public static long key(int chunkX, int chunkZ) {
        return (long)chunkX << 32 | (chunkZ & 0xffffffffL);
    }
    private record Edge(int ax,int az,int bx,int bz) {
        static Edge between(int x,int z,int u,int v){
            return x<u || x==u && z<v ? new Edge(x,z,u,v) : new Edge(u,v,x,z);
        }
    }
    /** Recover the exact filled chunk mask (including concavities and holes) from unit exterior edges. */
    public static Set<Long> decode(List<String> lines){
        if(lines.isEmpty()||lines.size()>16384)throw new IllegalArgumentException("outline size");
        var edges=new HashSet<Edge>();
        var rows=new HashMap<Integer,List<Integer>>();
        for(var line:lines){
            if(line.isBlank())continue;
            var c=line.strip().split("\\s+",5);
            if(c.length<4)throw new IllegalArgumentException("outline syntax");
            var n=new int[4];
            for(int i=0;i<4;i++){
                int t=Integer.parseInt(c[i]);
                if(t%16!=0||Math.abs((long)t)>30_000_000L)throw new IllegalArgumentException("chunk edge coordinate");
                n[i]=t/16;
            }
            if(Math.abs(n[0]-n[2])+Math.abs(n[1]-n[3])!=1)throw new IllegalArgumentException("non-unit edge");
            var e=Edge.between(n[0],n[1],n[2],n[3]);
            if(!edges.add(e))throw new IllegalArgumentException("duplicate edge");
            if(e.ax==e.bx)rows.computeIfAbsent(e.az,k->new ArrayList<>()).add(e.ax);
        }
        var owned=new HashSet<Long>(); var exterior=new HashSet<Edge>();
        for(var entry:rows.entrySet()){
            int z=entry.getKey(); var xs=entry.getValue();Collections.sort(xs);
            if(xs.size()%2!=0)throw new IllegalArgumentException("open outline");
            for(int i=0;i<xs.size();i+=2){
                int a=xs.get(i),b=xs.get(i+1);
                if(b-a>65536-owned.size())throw new IllegalArgumentException("territory area limit");
                for(int x=a;x<b;x++)owned.add(key(x,z));
            }
        }
        if(owned.isEmpty())throw new IllegalArgumentException("empty territory");
        for(long k:owned){int x=(int)(k>>32),z=(int)k;
            if(!owned.contains(key(x-1,z)))exterior.add(Edge.between(x,z,x,z+1));
            if(!owned.contains(key(x+1,z)))exterior.add(Edge.between(x+1,z,x+1,z+1));
            if(!owned.contains(key(x,z-1)))exterior.add(Edge.between(x,z,x+1,z));
            if(!owned.contains(key(x,z+1)))exterior.add(Edge.between(x,z+1,x+1,z+1));
        }
        if(!edges.equals(exterior))throw new IllegalArgumentException("outline did not round trip");
        return Set.copyOf(owned);
    }
}
