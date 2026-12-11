package dev.realwalkers.inkpaper;

import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.Opening;
import dev.cloudwindow.WindowGeometry.V;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.UUID;

/** Server-owned persistent frame pair descriptors. Never loads chunks or transports a player. */
final class PaperFrameRegistry extends SavedData {
    static final ResourceKey<Level> PAINTING=ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath("realwalkers","painting_world"));
    private static final Factory<PaperFrameRegistry> FACTORY=new Factory<>(PaperFrameRegistry::new,PaperFrameRegistry::load);
    static final int MAX_FRAMES=128;
    private final HashMap<UUID,Pair> frames=new HashMap<>();
    record End(ResourceKey<Level> dimension,Opening opening){
        End{
            java.util.Objects.requireNonNull(dimension);
            java.util.Objects.requireNonNull(opening);
            var o=opening.origin();
            if(!Double.isFinite(o.x())||!Double.isFinite(o.y())||!Double.isFinite(o.z())
                ||Math.abs(o.x())>29_999_984||Math.abs(o.z())>29_999_984||Math.abs(o.y())>4096)
                throw new IllegalArgumentException("invalid frame origin");
        }
    }
    record Pair(UUID key,UUID owner,End source,End target){
        Pair{
            java.util.Objects.requireNonNull(owner);
            if(source.dimension().equals(target.dimension())
                ||source.dimension().equals(PAINTING)==target.dimension().equals(PAINTING))
                throw new IllegalArgumentException("need exactly one painting-world endpoint");
            new PaperFrameRoute.Frame(key,source.opening(),target.opening());
        }
        PaperFrameRoute.Frame route(){return new PaperFrameRoute.Frame(key,source.opening(),target.opening());}
        End other(ResourceKey<Level> dimension){
            return source.dimension().equals(dimension)?target:target.dimension().equals(dimension)?source:null;
        }
    }
    static PaperFrameRegistry get(MinecraftServer server){
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY,"realwalkers_painting_frames");
    }
    boolean add(Pair link){
        if(frames.size()>=MAX_FRAMES||frames.containsKey(link.key()))return false;
        for(var other:frames.values()){
            if(near(other.source(),link.source())||near(other.source(),link.target())||
                near(other.target(),link.source())||near(other.target(),link.target()))return false;
        }
        frames.put(link.key(),link);setDirty();return true;
    }
    private static boolean near(End a,End b){
        if(!a.dimension().equals(b.dimension()))return false;
        var d=a.opening().origin().sub(b.opening().origin());
        return Math.abs(d.x())<Math.max(a.opening().width(),b.opening().width())&&
            Math.abs(d.z())<Math.max(a.opening().width(),b.opening().width())&&
            Math.abs(d.y())<Math.max(a.opening().height(),b.opening().height());
    }
    Pair forOwner(UUID frame,UUID requester){
        var p=frames.get(frame);
        return p!=null&&p.owner().equals(requester)?p:null;
    }
    static PaperFrameRegistry load(CompoundTag tag,HolderLookup.Provider provider){
        var data=new PaperFrameRegistry();
        for(var row:tag.getList("pairs",Tag.TAG_COMPOUND)){
            if(data.frames.size()>=MAX_FRAMES)break;
            if(!(row instanceof CompoundTag r))continue;
            try{data.add(new Pair(r.getUUID("key"),r.getUUID("owner"),decode(r.getCompound("source")),decode(r.getCompound("target"))));}
            catch(IllegalArgumentException ignored){}
        }
        data.setDirty(false);return data;
    }
    private static End decode(CompoundTag tag){
        if(!tag.contains("dim",Tag.TAG_STRING)||!tag.contains("face",Tag.TAG_STRING)||
            !tag.contains("x",Tag.TAG_ANY_NUMERIC)||!tag.contains("y",Tag.TAG_ANY_NUMERIC)||!tag.contains("z",Tag.TAG_ANY_NUMERIC))
            throw new IllegalArgumentException("incomplete frame");
        var location=ResourceLocation.tryParse(tag.getString("dim"));
        if(location==null)throw new IllegalArgumentException("invalid frame dimension");
        var dim=ResourceKey.create(Registries.DIMENSION,location);
        return new End(dim,new Opening(new V(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z")),
            Face.valueOf(tag.getString("face")),tag.getDouble("width"),tag.getDouble("height")));
    }
    private static CompoundTag encode(End e){
        var b=new CompoundTag();var a=e.opening();var v=a.origin();
        b.putString("dim",e.dimension().location().toString());b.putString("face",a.face().name());
        b.putDouble("x",v.x());b.putDouble("y",v.y());b.putDouble("z",v.z());
        b.putDouble("width",a.width());b.putDouble("height",a.height());return b;
    }
    @Override public CompoundTag save(CompoundTag data,HolderLookup.Provider provider){
        var rows=new ListTag();
        for(var p:frames.values()){
            var row=new CompoundTag();row.putUUID("key",p.key());row.putUUID("owner",p.owner());
            row.put("source",encode(p.source()));row.put("target",encode(p.target()));rows.add(row);
        }
        data.put("pairs",rows);return data;
    }
}
