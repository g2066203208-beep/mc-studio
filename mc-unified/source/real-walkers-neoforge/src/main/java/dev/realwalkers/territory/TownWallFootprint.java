package dev.realwalkers.territory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/** Derives practical wall columns from the actual claimed exterior and deliberate gate openings. */
public final class TownWallFootprint {
    public enum Profile {
        STARTER_WOOD_STONE(3,5), MECHANICAL_INDUSTRIAL(3,7);
        final int thickness,height;
        Profile(int thickness,int height){this.thickness=thickness;this.height=height;}
    }
    public record Gate(int x,int z,int roadWidth,boolean verticalWall) {
        public Gate {
            if(roadWidth<5||roadWidth>21||roadWidth%2==0)throw new IllegalArgumentException("gate use an odd width 5..21");
        }
        boolean intersects(int x,int z){
            long dx=Math.abs((long)this.x-x), dz=Math.abs((long)this.z-z);
            return verticalWall ? dx<=2 && dz<=roadWidth/2+1L : dz<=2 && dx<=roadWidth/2+1L;
        }
    }
    public record Column(int x,int z,int thicknessIndex,int height,boolean pier) {}
    private TownWallFootprint(){}
    /** Read-only. Returns town-side columns; roads are reserved including one shoulder each. */
    public static List<Column> plan(TerritoryMapGeometry geometry,String owner,Profile profile,List<Gate> gates) {
        Objects.requireNonNull(geometry);Objects.requireNonNull(profile);
        if(owner==null||owner.isBlank()||gates.size()>64)throw new IllegalArgumentException("invalid wall request");
        var laid=new LinkedHashMap<Long,Column>();
        for(var b:geometry.borders()){
            boolean sideA=owner.equals(b.sideA()),sideB=owner.equals(b.sideB());
            if(sideA==sideB)continue;
            boolean vertical=b.x1()==b.x2();
            int length=vertical?b.z2()-b.z1():b.x2()-b.x1();
            if(length!=16)throw new IllegalArgumentException("wall expects native claim edges");
            for(int i=0;i<length;i++)for(int depth=0;depth<profile.thickness;depth++){
                int inward=sideA?-1-depth:depth;
                int x=b.x1()+(vertical?inward:i),z=b.z1()+(vertical?i:inward);
                if(!owner.equals(geometry.ownerAtBlock(x,z))||gates.stream().anyMatch(g->g.intersects(x,z)))continue;
                boolean pier=depth==0 && Math.floorMod(vertical?z:x,8)==0;
                int height=depth==0&&(pier||Math.floorMod(vertical?z:x,4)<2)?profile.height+1:profile.height;
                var c=new Column(x,z,depth,height,pier);
                long key=ChunkTerritoryIndex.key(x,z);
                laid.merge(key,c,(a,d)->a.height()==d.height()?(a.pier()?a:d):(a.height()>d.height()?a:d));
            }
        }
        return List.copyOf(laid.values());
    }
}
