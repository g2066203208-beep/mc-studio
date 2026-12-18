package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dev.realwalkers.worldgen.CityFirstGenerator;

/** Starts a bounded herd once in verified pens; never respawns dead animals or forces chunks. */
@EventBusSubscriber(modid="realwalkers")
public final class CityHusbandry extends SavedData {
    private static final Factory<CityHusbandry> FACTORY=new Factory<>(CityHusbandry::new,CityHusbandry::load,null);
    private final Set<String> herd=new HashSet<>();
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%40!=0)return;
        var l=e.getServer().overworld();
        if(!(l.getChunkSource().getGenerator() instanceof CityFirstGenerator g))return;
        Set<String> seen=new HashSet<>();
        for(var p:l.players()){
            String town=WantedWarrants.location(l,p.blockPosition());
            if(town.isEmpty()||!seen.add(town))continue;
            var district=g.agriculture(l.getSeed(),town).orElse(null);
            if(district==null)continue;
            for(var pen:district.pens())
                if(pen.center().closerToCenterThan(p.position(),72))seedPen(l,town,pen);
        }
    }
    static void seedPen(ServerLevel l,String town,CityFirstGenerator.Pen p){
        var c=p.center();
        if(!CityPatrols.loaded(l,c)||!CityPatrols.walkable(l,c)||
           !l.getBlockState(c.offset(-8,0,-3)).is(Blocks.OAK_FENCE)||
           !l.getBlockState(c.offset(5,0,2)).is(Blocks.OAK_FENCE))return;
        var bank=l.getDataStorage().computeIfAbsent(FACTORY,"godone_livestock_roll");
        for(int i=0;i<4;i++){
            var key=town+"/"+c.asLong()+"/"+i;
            if(bank.herd.contains(key))continue;
            var pos=c.offset((i&1)*2,0,(i>>1)*2);
            if(!CityPatrols.walkable(l,pos))continue;
            Animal a=switch(p.species()){case 0->EntityType.COW.create(l);case 1->EntityType.SHEEP.create(l);default->EntityType.CHICKEN.create(l);};
            if(a==null)continue;
            a.setPersistenceRequired();a.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,i*91f,0);
            if(!l.noCollision(a,a.getBoundingBox()))continue;
            a.getPersistentData().putString("GodoneLivestockWard",town);
            if(l.addFreshEntity(a)){bank.herd.add(key);bank.setDirty();System.out.println("GODONE_LIVESTOCK_FIRST town="+town+" pen="+c+" species="+a.getType());}
        }
    }
    private static CityHusbandry load(CompoundTag n,HolderLookup.Provider ignored){
        var data=new CityHusbandry();
        for(var t:n.getList("Issued",Tag.TAG_STRING))data.herd.add(t.getAsString());return data;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
        var list=new ListTag();herd.stream().sorted().forEach(s->list.add(StringTag.valueOf(s)));n.put("Issued",list);return n;
    }
}
