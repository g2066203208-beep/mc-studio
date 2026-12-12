import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.rocksdb.ColumnFamilyDescriptor;
import org.rocksdb.ColumnFamilyHandle;
import org.rocksdb.ColumnFamilyOptions;
import org.rocksdb.DBOptions;
import org.rocksdb.RocksDB;

/** Read-only diagnostics for the pinned Voxy 0.6.0 RocksDB cache; run after game exit. */
public final class VoxyNativeCacheAudit {
    public static void main(String[] args) throws Exception {
        if (args.length!=4) throw new IllegalArgumentException("usage: dbPath centerChunkX centerChunkZ radius");
        int cx=Integer.parseInt(args[1]),cz=Integer.parseInt(args[2]),r=Integer.parseInt(args[3]);
        if(r<32 || r>512 || Math.abs((long)cx)>1_875_000 || Math.abs((long)cz)>1_875_000)
            throw new IllegalArgumentException("unsupported audit bounds");
        int side=2*r+1;
        var best=new byte[side*side];
        java.util.Arrays.fill(best,(byte)127);
        long[] keys=new long[5];
        RocksDB.loadLibrary();
        var handles=new ArrayList<ColumnFamilyHandle>();
        try (var columnOptions=new ColumnFamilyOptions();var dbOptions=new DBOptions()) {
            var families=List.of(new ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY,columnOptions),
                new ColumnFamilyDescriptor("world_sections".getBytes(StandardCharsets.UTF_8),columnOptions),
                new ColumnFamilyDescriptor("id_mappings".getBytes(StandardCharsets.UTF_8),columnOptions));
            try(var db=RocksDB.openReadOnly(dbOptions,args[0],families,handles,false)){
                try(var entries=db.newIterator(handles.get(1))){
                    for(entries.seekToFirst();entries.isValid();entries.next()){
                        byte[] raw=entries.key();
                        if(raw.length!=8)throw new IllegalStateException("section key length "+raw.length);
                        long id=ByteBuffer.wrap(raw).getLong();
                        int mip=(int)(id>>>60);
                        if(mip>4)throw new IllegalStateException("unexpected LOD "+mip);
                        int sx=(int)((id<<36)>>40),sz=(int)((id<<12)>>40);
                        int width=2<<mip, x0=sx*width-cx+r, z0=sz*width-cz+r;
                        if(x0>=side||z0>=side||x0+width<=0||z0+width<=0)continue;
                        keys[mip]++;
                        for(int z=Math.max(0,z0);z<Math.min(side,z0+width);z++)
                            for(int x=Math.max(0,x0);x<Math.min(side,x0+width);x++){
                                int i=z*side+x;
                                if(mip<best[i])best[i]=(byte)mip;
                            }
                    }
                    entries.status();
                } finally {
                    for(var h:handles)h.close();
                }
            }
        }
        System.out.println("Stored section keys in bounding square by LOD: "+java.util.Arrays.toString(keys));
        // Footprints for any cached Y and any mip. AIR and placeholders are not excluded.
        for(int inner=0;inner<r;inner+=32){
            int outer=Math.min(r,inner+32), total=0, marked=0;
            long[] byDetail=new long[5];
            for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++){
                int d=x*x+z*z;
                if(d<=outer*outer && (inner==0||d>inner*inner)){
                    total++;
                    byte lod=best[(z+r)*side+x+r];
                    if(lod<5){marked++;byDetail[lod]++;}
                }
            }
            System.out.printf(Locale.ROOT,"%d..%d: %d/%d (%.1f%%) indexed, finest by LOD %s%n",
                    inner,outer,marked,total,100.0*marked/total,java.util.Arrays.toString(byDetail));
        }
    }
}
