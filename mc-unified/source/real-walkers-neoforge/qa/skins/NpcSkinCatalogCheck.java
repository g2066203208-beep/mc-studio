import dev.realwalkers.skins.NpcSkinCatalog;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;

public final class NpcSkinCatalogCheck {
    public static void main(String[] ignored) {
        var candidates = new ArrayList<String>();
        for (int i = 0; i < 298; i++) {
            candidates.add(String.format("%064x\t%s\teye-animation-verified", i+32, (i%2)==0?"wide":"slim"));
        }
        var reverse = new ArrayList<>(candidates);
        Collections.reverse(reverse);
        var catalog = NpcSkinCatalog.decode(candidates);
        if (!catalog.equals(NpcSkinCatalog.decode(reverse))) throw new AssertionError("order unstable");
        var claimed = new HashSet<String>();
        for (int i=0;i<298;i++) {
            var npc = new UUID(1234,i);
            var a = NpcSkinCatalog.choose(catalog,claimed,npc,71);
            var b = NpcSkinCatalog.choose(catalog,claimed,npc,71);
            if (a==null||!a.equals(b)||!claimed.add(a.digest())) throw new AssertionError("allocation failed "+i);
        }
        if (NpcSkinCatalog.choose(catalog,claimed,new UUID(0,0),71)!=null) throw new AssertionError("repeated after exhaustion");
        boolean rejected=false;
        candidates.add(candidates.getFirst().replace("\twide","\tslim"));
        try { NpcSkinCatalog.decode(candidates); } catch (IllegalArgumentException expected) { rejected=true; }
        if (!rejected) throw new AssertionError("duplicate accepted");
        rejected=false;
        try { NpcSkinCatalog.decode(java.util.List.of("a".repeat(64)+"\twide\tasset-only")); }
        catch(IllegalArgumentException expected){rejected=true;}
        if(!rejected)throw new AssertionError("unverified asset passed");
        System.out.println("Godone NPC skin allocation: 298 distinct draws, stable sorting, exhaustion and qualification passed");
    }
}
