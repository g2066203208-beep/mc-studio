package dev.realwalkers.territory;
import java.util.HashSet;
public final class TerritoryHundredCheck {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        var a=TerritoryHundredPlan.make(731,24,24,k->false);
        check(a.size()==100);check(a.equals(TerritoryHundredPlan.make(731,24,24,k->false)));
        check(!a.equals(TerritoryHundredPlan.make(732,24,24,k->false)));
        var chunks=new HashSet<Long>();var icons=new HashSet<Integer>();
        for(var c:a){
            check(c.size()>=500&&c.size()<=600);check(icons.add(c.banner()));
            check(c.centerX()>>4>=c.minX()&&c.centerX()>>4<=c.maxX());
            for(int z=c.minZ();z<=c.maxZ();z++)for(int x=c.minX();x<=c.maxX();x++)
                check(chunks.add(ChunkTerritoryIndex.key(x,z)));
        }
        var a0=a.getFirst();
        var occupied=ChunkTerritoryIndex.key(a0.minX(),a0.minZ());
        check(TerritoryHundredPlan.make(731,24,24,k->k==occupied).stream()
            .noneMatch(c->a0.minX()>=c.minX()&&a0.minX()<=c.maxX()&&a0.minZ()>=c.minZ()&&a0.minZ()<=c.maxZ()));
        System.out.printf("100 territories; %,d nonoverlapping claimed chunks; 100 unique icon IDs%n",chunks.size());
    }
}
