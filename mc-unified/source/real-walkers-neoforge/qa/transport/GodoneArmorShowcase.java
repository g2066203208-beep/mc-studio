package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Same-world ephemeral actors wearing the actual registered player-style armor items. */
@EventBusSubscriber(modid="aeroprobe")
public final class GodoneArmorShowcase {
    private static final boolean ON=Boolean.getBoolean("godone.armorShowcase");
    private static final Path OUT=Path.of(System.getProperty("godone.dwarfFilm","evidence/godone-npc-armor-676"));
    private static final boolean FULL_FIRST=Boolean.getBoolean("godone.armorFullFirst");
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static final int Z=12477;
    private static final int[] X={-8623,-8621,-8619,-8617};
    private static final List<Mob> displayed=new ArrayList<>();
    private static final List<Outfit> outfits=new ArrayList<>();
    private record Outfit(String key,EnumMap<EquipmentSlot,ArmorItem> items){}
    private static ServerPlayer camera;
    private static Vec3 home;
    private static GameType mode;
    private static long day,game,armed,since;
    private static float yaw,pitch;
    private static int cursor,pages;
    private static volatile boolean staged,closed;
    private static boolean done;
    private GodoneArmorShowcase(){}
    private static List<Outfit> catalog(){if(FULL_FIRST)return groupedCatalog();

        Map<String,List<EnumMap<EquipmentSlot,ArmorItem>>> map=new LinkedHashMap<>();
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted(Comparator.comparing(ResourceLocation::toString)).toList()){
            Item item=BuiltInRegistries.ITEM.get(id);
            if(!(item instanceof ArmorItem a))continue;
            EquipmentSlot slot=a.getEquipmentSlot();
            if(slot==EquipmentSlot.BODY)continue;
            String variant=id.toString().replaceFirst("_(helmet|chestplate|leggings|boots|hat|tunic|pants|cap|shoes|armor|hood|helm|mask|greaves|plate)$","");
            String key=a.getMaterial().unwrapKey().map(k->k.location().toString()).orElse(variant);
            if(!"minecraft".equals(id.getNamespace()))key=variant;
            var group=map.computeIfAbsent(key,k->new ArrayList<>());
            var outfit=group.stream().filter(x->!x.containsKey(slot)).findFirst().orElseGet(()->{var x=new EnumMap<EquipmentSlot,ArmorItem>(EquipmentSlot.class);group.add(x);return x;});
            outfit.put(slot,a);
        }
        List<Outfit> out=new ArrayList<>();
        map.forEach((id,groups)->{for(int i=0;i<groups.size();i++)out.add(new Outfit(id+(i==0?"":" "+(i+1)),groups.get(i)));});
        return out;
    }
    private static List<Outfit> groupedCatalog(){
        Map<String,EnumMap<EquipmentSlot,ArmorItem>> bySet=new LinkedHashMap<>();
        Map<String,ArmorItem> armor=new LinkedHashMap<>();
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted(Comparator.comparing(ResourceLocation::toString)).toList()){
            if(!(BuiltInRegistries.ITEM.get(id) instanceof ArmorItem a)||!List.of(SLOTS).contains(a.getEquipmentSlot()))continue;
            String k=id.toString();
            armor.put(k,a);
            String set=k.replaceFirst("_(helmet|chestplate|leggings|boots|hat|tunic|pants|cap|shoes|hood|helm|greaves)$","");
            bySet.computeIfAbsent(set,x->new EnumMap<>(EquipmentSlot.class)).putIfAbsent(a.getEquipmentSlot(),a);
        }
        var out=new ArrayList<Outfit>();var used=new HashSet<ArmorItem>();
        bySet.forEach((key,value)->{if(value.size()==4){out.add(new Outfit(key,value));used.addAll(value.values());}});
        String[][] nativeFamilies={
            {"knight","armet","knight_chestplate","knight_leggings","knight_boots"},
            {"jousting","stechhelm","jousting_chestplate","jousting_leggings","jousting_boots"},
            {"gothic","sallet","gothic_chestplate","gothic_leggings","gothic_boots"},
            {"reinforced chainmail","kettlehat","platemail_chestplate","platemail_leggings","platemail_boots"},
            {"crusader","greathelm","crusader_chestplate","crusader_leggings","crusader_boots"},
            {"quilted","coif","gambeson_chestplate","pantyhose","gambeson_boots"},
            {"xiv century knight","bascinet","xivcenturyknight_chestplate","xivcenturyknight_leggings","xivcenturyknight_boots"},
            {"kastenbrust","grand_bascinet","kastenbrust_chestplate","kastenbrust_leggings","kastenbrust_boots"}
        };
        for(var row:nativeFamilies){
            var set=new EnumMap<EquipmentSlot,ArmorItem>(EquipmentSlot.class);
            for(int i=0;i<SLOTS.length;i++){
                var item=armor.get("magistuarmory:"+row[i+1]);
                if(item!=null&&item.getEquipmentSlot()==SLOTS[i])set.put(SLOTS[i],item);
            }
            if(set.size()==4){out.add(new Outfit("magistuarmory:"+row[0],set));used.addAll(set.values());}
        }
        // Reserve a page boundary before individual wearables; never pad with fabricated outfits.
        armor.forEach((key,item)->{
            if(used.contains(item))return;var single=new EnumMap<EquipmentSlot,ArmorItem>(EquipmentSlot.class);
            single.put(item.getEquipmentSlot(),item);out.add(new Outfit(key,single));
        });
        return out;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var w=s.overworld();long t=s.getTickCount();
        if(!ON||closed||s.getPlayerCount()!=1||t<140||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(camera==null){
                Files.createDirectories(OUT);camera=s.getPlayerList().getPlayers().getFirst();home=camera.position();mode=camera.gameMode.getGameModeForPlayer();
                yaw=camera.getYRot();pitch=camera.getXRot();day=w.getDayTime();game=w.getGameTime();w.setDayTime(3900);
                camera.setGameMode(GameType.SPECTATOR);camera.connection.teleport(-8619.5,126.7,12471.5,0,12);
                outfits.addAll(catalog());armed=t;return;
            }
            if(done){
                if(Files.isRegularFile(OUT.resolve("capture-done"))||t-since>150) {restore(w);closed=true;}
                return;
            }
            if(!staged&&t-armed>=100){if(!stage(w))throw new IllegalStateException("no armor actors on existing pavement");staged=true;}
            if(!staged||!Files.isRegularFile(OUT.resolve("recording")))return;
            if(since==0)since=t;
            if(t-since==52) for(var a:displayed){a.setYRot(35);a.setYBodyRot(35);a.setYHeadRot(35);}
            if(t-since<112)return;
            if(cursor<outfits.size()&&pages<64){if(!stage(w))throw new IllegalStateException("next armor row blocked");since=t;return;}
            Files.writeString(OUT.resolve("result.txt"),"native NPC outfits displayed "+cursor+"/"+outfits.size()+" pages="+pages+"\n");
            Files.writeString(OUT.resolve("shot-done"),"native armor gallery finished");done=true;
        }catch(Exception ex){LogUtils.getLogger().error("Godone armor showcase incomplete",ex);
            try{Files.writeString(OUT.resolve("failure.txt"),ex.toString());Files.writeString(OUT.resolve("shot-done"),"incomplete");}catch(Exception ignored){}
            done=true;since=t;
        }
    }
    private static boolean stage(ServerLevel w)throws Exception{
        clear();var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("realwalkers:walker"));
        for(int i=0;i<X.length&&cursor<outfits.size();i++){
            var set=outfits.get(cursor);
            if(FULL_FIRST&&i>0&&set.items.size()!=outfits.get(cursor-1).items.size())break;
            var feet=floor(w,X[i]);if(feet==null||!(type.create(w) instanceof Mob m))return false;
            m.setNoAi(true);m.setInvulnerable(true);m.addTag("godone_armor_witness");
            var label=set.key.substring(set.key.indexOf(':')+1).replace('_',' ');
            m.setCustomName(Component.literal(label));m.setCustomNameVisible(true);
            m.moveTo(feet.getX()+.5,feet.getY(),Z+.5,180,0);
            m.setYBodyRot(180);m.setYHeadRot(180);
            for(var x:set.items.entrySet()){m.setItemSlot(x.getKey(),new ItemStack(x.getValue()));m.setDropChance(x.getKey(),0);}
            if(!w.noCollision(m,m.getBoundingBox())||!w.addFreshEntity(m))return false;
            displayed.add(m);cursor++;
            var ids=set.items.values().stream().map(x->BuiltInRegistries.ITEM.getKey(x).toString()).toList();
            Files.writeString(OUT.resolve("armor-registry.tsv"),pages+"\t"+label+"\t"+m.getUUID()+"\t"+String.join(",",ids)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        }
        pages++;
        return !displayed.isEmpty();
    }
    private static BlockPos floor(ServerLevel w,int x){
        for(int y=129;y>=120;y--){
            var p=new BlockPos(x,y,Z);
            if(!w.hasChunkAt(p))return null;
            if(w.getBlockState(p).isAir()&&w.getBlockState(p.above()).isAir()&&!w.getBlockState(p.below()).getCollisionShape(w,p.below()).isEmpty())return p;
        }
        return null;
    }
    private static void clear(){for(var m:displayed)if(!m.isRemoved())m.discard();displayed.clear();}
    @SubscribeEvent public static void stop(ServerStoppingEvent e){if(ON&&camera!=null)restore(e.getServer().overworld());}
    private static void restore(ServerLevel w){
        clear();if(camera!=null){ camera.connection.teleport(home.x,home.y,home.z,yaw,pitch); camera.setGameMode(mode);camera=null; }
        w.setDayTime(day+Math.max(0,w.getGameTime()-game));
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client{
        static int stable;static boolean previous,hidden;
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(!ON)return;var mc=Minecraft.getInstance();
            if(closed){if(hidden)mc.options.hideGui=previous;mc.stop();return;}
            if(!staged||mc.player==null||mc.screen!=null||Math.abs(mc.player.getZ()-12471.5)>1||mc.levelRenderer.countRenderedSections()<14)return;
            if(++stable==40)try{
                if(FULL_FIRST){previous=mc.options.hideGui;mc.options.hideGui=true;hidden=true;}
                Files.writeString(OUT.resolve("ready"),"original save real Godone NPC armor row ready");
            }catch(Exception ignored){}
        }
    }
}
