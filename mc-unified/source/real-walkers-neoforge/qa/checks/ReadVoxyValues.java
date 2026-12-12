import java.nio.charset.StandardCharsets;
import java.util.*;
import org.rocksdb.*;
/** Pinned Voxy 0.6.0 store reader. No writes, iteration or game-side dependencies. */
public final class ReadVoxyValues {
 public static void main(String... argv) throws Exception {
  if (argv.length < 2 || argv.length > 513) throw new IllegalArgumentException("Expected store and 1–512 hexadecimal keys");
  RocksDB.loadLibrary();
  var h=new ArrayList<ColumnFamilyHandle>();
  try(var opts=new DBOptions(); var cf=new ColumnFamilyOptions()) {
   var schema=List.of(new ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY,cf),
    new ColumnFamilyDescriptor("world_sections".getBytes(StandardCharsets.UTF_8),cf),
    new ColumnFamilyDescriptor("id_mappings".getBytes(StandardCharsets.UTF_8),cf));
   try(var db=RocksDB.openReadOnly(opts,argv[0],schema,h,false)) {
    for(String arg:Arrays.copyOfRange(argv,1,argv.length)) {
     byte[] key=HexFormat.of().parseHex(arg.replace("m:",""));
     byte[] val=db.get(h.get(arg.startsWith("m:")?2:1),key);
     System.out.println(arg+" "+(val==null?"absent":Base64.getEncoder().encodeToString(val)));
    }
   } finally {for(var c:h)c.close();}
  }
 }
}
