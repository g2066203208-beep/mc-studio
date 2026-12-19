package qa;

import dev.realwalkers.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class CityMenuCapture {
    private static final Path META=Path.of("lineage-reload-fixture.properties");
    private static int ticks;
    private static void check(boolean ok,String name){if(!ok)throw new IllegalStateException(name);}
    private static void close(Minecraft m){m.execute(m::stop);}
    private static void same(double a,double b,String name){check(Math.abs(a-b)<1e-5,name+": "+a+" vs "+b);}
    @SubscribeEvent static void tick(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();
        var s=m.getSingleplayerServer();
        if(s==null||m.player==null||m.level==null||m.screen!=null||m.getOverlay()!=null)return;
        if(++ticks!=110)return;
        var id=m.player.getUUID();
        s.execute(()->{
          try {
            var l=s.overworld();var player=s.getPlayerList().getPlayer(id);
            check(player!=null,"local player");
            var meta=new Properties();
            var tags=player.getPersistentData().getCompound("PlayerPersisted");
            var origin=tags.getCompound("GodoneWorldOrigin");
            var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("realwalkers","walker"));
            if(!Files.exists(META)){
              player.teleportTo(l,149,79,54,Set.of(),0,0);
              int n=0;
              for(var race:CharacterLineage.values()){
                if(race==CharacterLineage.UNSET||race==CharacterLineage.OUTWORLDER)continue;
                var w=(Walker)type.create(l);
                check(w!=null,"actor factory");
                w.moveTo(144.1+(n%5)*1.7,79,54.1+(n/5)*1.7,180,0);
                w.setNoAi(true);w.setNoGravity(true);w.setPersistenceRequired();w.setInvulnerable(true);
                check(l.addFreshEntity(w),"spawned fixture "+race);
                w.setLineage(race);
                meta.setProperty("npc."+w.getUUID(),race.id());
                n++;
              }
              check(n==25,"fixture count");
              var playerSource=player.createCommandSourceStack().withPermission(2);
              var cmd=s.getCommands();
              cmd.performPrefixedCommand(playerSource,"godone_lineage set @s unset");
              double scale=player.getAttributeValue(Attributes.SCALE);
              double grav=player.getAttributeValue(Attributes.GRAVITY);
              cmd.performPrefixedCommand(playerSource,"godone_lineage set @s fairy");
              check(CharacterLineageAccess.read(player)==CharacterLineage.FAIRY,"command assigned fairy");
              same(player.getAttributeValue(Attributes.SCALE),scale*.54,"fairy scale");
              same(player.getAttributeValue(Attributes.GRAVITY),grav*.40,"fairy gravity");
              cmd.performPrefixedCommand(playerSource,"godone_lineage set @s unset");
              same(player.getAttributeValue(Attributes.SCALE),scale,"clear scale");
              same(player.getAttributeValue(Attributes.GRAVITY),grav,"clear gravity");
              cmd.performPrefixedCommand(playerSource,"godone_lineage set @s fairy");
              check(!origin.isEmpty(),"existing configured world origin present");
              meta.setProperty("player.origin",origin.toString());
              meta.setProperty("player.faith",tags.getString("GodoneDeity"));
              meta.setProperty("player.id",id.toString());
              meta.setProperty("player.scale",Double.toString(scale*.54));
              meta.setProperty("player.gravity",Double.toString(grav*.40));
              try(var out=Files.newOutputStream(META)){meta.store(out,"isolated lineage test manifest");}
              System.out.println("GODONE_REAL_RELOAD_SEEDED npcs="+n+" player=fairy cleared_modifiers=true");
            } else {
              try(var in=Files.newInputStream(META)){meta.load(in);}
              check(id.toString().equals(meta.getProperty("player.id")),"same local player");
              check(CharacterLineageAccess.read(player)==CharacterLineage.FAIRY,"rejoined player lineage");
              check(origin.toString().equals(meta.getProperty("player.origin")),"world origin and background retained");
              check(tags.getString("GodoneDeity").equals(meta.getProperty("player.faith")),"faith retained");
              same(player.getAttributeValue(Attributes.SCALE),Double.parseDouble(meta.getProperty("player.scale")),"rejoin scale");
              same(player.getAttributeValue(Attributes.GRAVITY),Double.parseDouble(meta.getProperty("player.gravity")),"rejoin gravity");
              int n=0;
              for(var key:meta.stringPropertyNames()){
                if(!key.startsWith("npc."))continue;
                var w=l.getEntity(UUID.fromString(key.substring(4)));
                check(w instanceof Walker a&&a.lineage().id().equals(meta.getProperty(key)),"disk NPC "+meta.getProperty(key));
                if(meta.getProperty(key).equals("fairy")){
                  var a=(Walker)w;
                  same(a.getAttributeValue(Attributes.SCALE),a.getAttributeBaseValue(Attributes.SCALE)*.54,"NPC reloaded fairy scale");
                  same(a.getAttributeValue(Attributes.GRAVITY),a.getAttributeBaseValue(Attributes.GRAVITY)*.40,"NPC reloaded fairy gravity");
                }
                n++;
              }
              check(n==25,"reloaded fixture count");
              System.out.println("GODONE_REAL_RELOAD_PASS same_uuids="+n+" player=fairy origin=true faith=true fairy_player_npc_scale_gravity=true");
            }
          }catch(Throwable t){System.err.println("GODONE_REAL_RELOAD_FAILURE "+t);t.printStackTrace();}
          finally{close(m);}
        });
    }
}
