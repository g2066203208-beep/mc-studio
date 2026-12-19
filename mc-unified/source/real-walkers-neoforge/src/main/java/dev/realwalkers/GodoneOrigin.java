package dev.realwalkers;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Versioned, world-owned origin selected before creating the world. Absent on legacy saves. */
public final class GodoneOrigin {
    public enum Kind { EXISTING, RISING, WILD, GODLESS }
    public enum Background { DEFAULT, FARM, ORPHANAGE, SEWER, NOBLE, APPRENTICE, MERCHANT, GUARD, COURIER, HEALER, TRAVELER }
    public enum BodySize { STANDARD, CHILD }
    public record Deity(String id,String name,String icon,int color,String lore){}
    private static final String FILE="godone-origin.dat";
    private static final List<Deity> CATALOG=List.of(
        new Deity("villager","村民神","minecraft:emerald",0xff69dab3,"市集、耕作与互助。护佑务农的居民、工匠与行商。"),
        new Deity("mechanical","机械神","create:cogwheel",0xffe6b36e,"齿轮、工坊与机械。崇尚机械协作与工坊制造。"),
        new Deity("arcane","奥术神","minecraft:ender_eye",0xffb59ce9,"秘法、知识与探索。门徒以秘术探索未知与遗迹。"),
        new Deity("undead","亡灵神","minecraft:rotten_flesh",0xff99b782,"僵尸与亡灵的神明。夜行亡灵以此神为庇护。"),
        new Deity("illager","灾厄神","minecraft:ominous_bottle",0xffde8c87,"灾厄村民的神明。灾厄村民与法术施行者的庇护神。"),
        new Deity("angel","天使神","minecraft:feather",0xfff2dba1,"天界与秩序。天界的主神，主持神明议会。"));
    public record Choice(Kind kind,String god,String faithId,String faction,Background background,BodySize bodySize,CharacterLineage lineage) {
        public Choice(Kind kind,String god,String faithId,String faction){
            this(kind,god,faithId,faction,Background.DEFAULT,BodySize.STANDARD);
        }
        public Choice(Kind kind,String god,String faithId,String faction,Background background){
            this(kind,god,faithId,faction,background,BodySize.STANDARD);
        }
        public Choice(Kind kind,String god,String faithId,String faction,Background background,BodySize bodySize){
            this(kind,god,faithId,faction,background,bodySize,CharacterLineage.UNSET);
        }
        public Choice withLineage(CharacterLineage next){
            return new Choice(kind,god,faithId,faction,background,bodySize,next);
        }
        public Choice{
            Objects.requireNonNull(kind);Objects.requireNonNull(god);Objects.requireNonNull(faithId);Objects.requireNonNull(faction);
            Objects.requireNonNull(background);Objects.requireNonNull(bodySize);Objects.requireNonNull(lineage);
            if(bodySize!=BodySize.STANDARD&&!supportsBodySize(kind,god,background))
                throw new IllegalArgumentException("Body size is not available for this origin");
            if(background!=Background.DEFAULT&&!supportsBackground(kind,god))throw new IllegalArgumentException("Background is not available for this faith");
            if((kind==Kind.RISING&&lineage!=CharacterLineage.UNSET&&lineage!=CharacterLineage.OUTWORLDER)
                ||(kind!=Kind.RISING&&lineage==CharacterLineage.OUTWORLDER)
                ||(kind==Kind.EXISTING&&god.equals("angel")&&lineage!=CharacterLineage.UNSET))
                throw new IllegalArgumentException("Narrative origin and lineage are incompatible");
            switch(kind){
                case EXISTING->{if(existing(god).isEmpty()||!faithId.equals("godone:"+god)||!faction.equals(god))throw new IllegalArgumentException();}
                case RISING,WILD->{
                    String prefix=kind==Kind.RISING?"rising_":"wild_";
                    if(!god.matches(prefix+"[a-f0-9]{12}")||!faithId.equals("godone:"+god)||!faction.equals(god))throw new IllegalArgumentException();
                }
                case GODLESS->{if(!god.isEmpty()||!faithId.isEmpty()||!faction.equals("godless"))throw new IllegalArgumentException();}
            }
        }
        public boolean hardcore(){return kind==Kind.GODLESS;}
        CompoundTag tag(){
            var n=new CompoundTag();n.putInt("Version",1);n.putString("Kind",kind.name());
            n.putString("God",god);n.putString("Faith",faithId);n.putString("Faction",faction);n.putString("Background",background.name());
            n.putString("BodySize",bodySize.name());
            if(lineage!=CharacterLineage.UNSET)n.putString("Lineage",lineage.id());return n;
        }
    }
    public static List<Deity> catalogue(){return CATALOG;}
    public static Optional<Deity> existing(String id){return CATALOG.stream().filter(d->d.id.equals(id)).findFirst();}
    public static boolean supportsBackground(Kind kind,String god){return kind==Kind.EXISTING&&!"angel".equals(god);}
    public static boolean supportsBodySize(Kind kind,String god,Background background){
        return supportsBackground(kind,god)&&background!=null&&background!=Background.DEFAULT;
    }
    public static Choice choose(Kind kind,String key){return choose(kind,key,Background.DEFAULT);}
    public static Choice choose(Kind kind,String key,Background background){
        return choose(kind,key,background,BodySize.STANDARD);
    }
    public static Choice choose(Kind kind,String key,Background background,BodySize bodySize){
        Objects.requireNonNull(background);Objects.requireNonNull(bodySize);
        if(bodySize!=BodySize.STANDARD&&!supportsBodySize(kind,key,background))
            throw new IllegalArgumentException("Body size is not available for this origin");
        if(background!=Background.DEFAULT&&!supportsBackground(kind,key))throw new IllegalArgumentException("Background is not available for this faith");
        return switch(kind){
            case EXISTING->new Choice(kind,key,"godone:"+key,key,background,bodySize);
            case GODLESS->new Choice(kind,"","","godless");
            case WILD->throw new IllegalArgumentException("Wild is legacy only");
            case RISING->{
                String id=(kind==Kind.RISING?"rising_":"wild_")+UUID.randomUUID().toString().replace("-","").substring(0,12);
                yield new Choice(kind,id,"godone:"+id,id);
            }
        };
    }
    static Optional<Choice> decode(CompoundTag n){
        if(n.getInt("Version")!=1)return Optional.empty();
        try{return Optional.of(new Choice(Kind.valueOf(n.getString("Kind")),n.getString("God"),n.getString("Faith"),n.getString("Faction"),
            n.contains("Background")?Background.valueOf(n.getString("Background")):Background.DEFAULT,
            n.contains("BodySize")?BodySize.valueOf(n.getString("BodySize")):BodySize.STANDARD,
            CharacterLineage.byId(n.getString("Lineage"))));}
        catch(IllegalArgumentException e){return Optional.empty();}
    }
    public static Optional<Choice> read(Path root) throws IOException {
        Path path=root.resolve(FILE);if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))return Optional.empty();
        return decode(NbtIo.readCompressed(path,NbtAccounter.create(8192)));
    }
    public static void writeNew(Path root,Choice c) throws IOException{
        var marker=root.resolve(FILE);
        if(Files.exists(marker,LinkOption.NOFOLLOW_LINKS)){
            if(read(root).filter(c::equals).isPresent())return;
            throw new FileAlreadyExistsException(marker.toString());
        }
        var tmp=Files.createTempFile(root,"godone-origin-",".tmp");
        try{
            NbtIo.writeCompressed(c.tag(),tmp);
            try{Files.move(tmp,marker,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,marker);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
