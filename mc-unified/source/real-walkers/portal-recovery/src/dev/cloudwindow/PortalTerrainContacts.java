package dev.cloudwindow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;
import static dev.cloudwindow.ShipPortalSpan.*;

/** Read-only terrain collision query for each half of an identified straddling body. */
final class PortalTerrainContacts {
    static final int MAX_BLOCKS=4096,MAX_CONTACTS=384;
    enum Health { READY, MISSING_CHUNK, LIMIT_EXCEEDED }
    interface Terrain {
        boolean loaded(int x,int z);
        Iterable<Box> shapes(Box bounds);
    }
    record Contact(Piece ship,Box terrain,Box overlap){}
    record Probe(Health health,List<Contact> overlaps,int piecesRead){
        Probe{overlaps=List.copyOf(overlaps);}
    }

    static Terrain of(ServerLevel level){
        return new Terrain(){
            @Override public boolean loaded(int x,int z){return level.hasChunkAt(new BlockPos(x,level.getMinBuildHeight(),z));}
            @Override public Iterable<Box> shapes(Box b){
                var vv=new AABB(b.min().x(),b.min().y(),b.min().z(),b.max().x(),b.max().y(),b.max().z());
                var shapes=level.getBlockCollisions(null,vv);
                var out=new ArrayList<Box>();
                for(var s:shapes) for(var a:s.toAabbs()){
                    if(out.size()>MAX_CONTACTS)return out;
                    out.add(new Box(new V(a.minX,a.minY,a.minZ),new V(a.maxX,a.maxY,a.maxZ)));
                }
                return out;
            }
        };
    }
    static Probe query(Span body,Terrain from,Terrain to){
        if(body.source().size()+body.target().size()>MAX_CONTACTS)
            return new Probe(Health.LIMIT_EXCEEDED,List.of(),0);
        var out=new ArrayList<Contact>();
        int read=0;
        for(var side:Side.values()){
            var terrain=side==Side.SOURCE?from:to;
            var pieces=side==Side.SOURCE?body.source():body.target();
            for(var piece:pieces){
                var b=piece.bounds();
                int x0=Mth.floor(b.min().x()),x1=Mth.floor(Math.nextDown(b.max().x()));
                int y0=Mth.floor(b.min().y()),y1=Mth.floor(Math.nextDown(b.max().y()));
                int z0=Mth.floor(b.min().z()),z1=Mth.floor(Math.nextDown(b.max().z()));
                long budget=(long)(x1-x0+1)*(y1-y0+1)*(z1-z0+1);
                if(budget<1||budget+read>MAX_BLOCKS)return new Probe(Health.LIMIT_EXCEEDED,List.of(),read);
                read+=(int)budget;
                for(int cx=x0>>4;cx<=x1>>4;cx++)for(int cz=z0>>4;cz<=z1>>4;cz++)
                    if(!terrain.loaded(cx<<4,cz<<4))return new Probe(Health.MISSING_CHUNK,List.of(),read);
                int scanned=0;
                for(var collider:terrain.shapes(b)){
                    if(++scanned>MAX_CONTACTS||out.size()>=MAX_CONTACTS)
                        return new Probe(Health.LIMIT_EXCEEDED,List.of(),read);
                    var overlap=intersect(b,collider);
                    if(overlap!=null)out.add(new Contact(piece,collider,overlap));
                }
            }
        }
        return new Probe(Health.READY,out,read);
    }
    private static Box intersect(Box p,Box q){
        var a=new V(Math.max(p.min().x(),q.min().x()),Math.max(p.min().y(),q.min().y()),Math.max(p.min().z(),q.min().z()));
        var b=new V(Math.min(p.max().x(),q.max().x()),Math.min(p.max().y(),q.max().y()),Math.min(p.max().z(),q.max().z()));
        return a.x()<b.x()&&a.y()<b.y()&&a.z()<b.z()?new Box(a,b):null;
    }
    private PortalTerrainContacts(){}
}
