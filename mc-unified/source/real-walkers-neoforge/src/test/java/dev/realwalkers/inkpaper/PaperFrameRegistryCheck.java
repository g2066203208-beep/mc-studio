package dev.realwalkers.inkpaper;
import java.util.UUID;
import dev.cloudwindow.WindowGeometry.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public final class PaperFrameRegistryCheck {
    public static void main(String[] args){
        var owner=UUID.randomUUID();var key=UUID.randomUUID();
        var src=new PaperFrameRegistry.End(Level.OVERWORLD,new Opening(new V(8,70,9),Face.SOUTH,2,2.5));
        var dst=new PaperFrameRegistry.End(PaperFrameRegistry.PAINTING,new Opening(new V(20,-57,28),Face.EAST,2,2.5));
        var first=new PaperFrameRegistry.Pair(key,owner,src,dst);
        var store=new PaperFrameRegistry();
        if(!store.add(first)||store.add(first)||store.add(new PaperFrameRegistry.Pair(UUID.randomUUID(),owner,src,dst)))
            throw new AssertionError("duplicate pair or occupied frame");
        var disk=store.save(new CompoundTag(),null);
        var restored=PaperFrameRegistry.load(disk,null);
        var result=restored.forOwner(key,owner);
        if(!first.equals(result)||!result.other(Level.OVERWORLD).equals(dst)||!result.other(PaperFrameRegistry.PAINTING).equals(src)
            ||result.other(Level.NETHER)!=null||restored.forOwner(key,UUID.randomUUID())!=null)
            throw new AssertionError("pair identities, orientations, or ownership lost");
        try{new PaperFrameRegistry.Pair(key,owner,src,src);throw new AssertionError("same dimension accepted");}
        catch(IllegalArgumentException expected){}
        System.out.println("PaperFrameRegistryCheck: persistent two-ended vertical frames, exact round trip, owner isolation, duplicate and non-paint links rejected.");
    }
}
