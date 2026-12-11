package dev.cloudwindow;

import dev.realwalkers.Walkers;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Single-save QA only. Give two real mobs one bounded lateral movement; never duplicates a save. */
final class SplitAxisMobFixture {
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("portal_x0_mob_fixture");
    private final Map<UUID,String> sent=new HashMap<>();
    private int age;
    private boolean initialized;

    void tick(ServerLevel source,ServerLevel destination,AxisSeamLink link,int floor){
        if(initialized||++age<140||!destination.players().isEmpty())return;
        initialized=true;
        probe(source,destination,link,floor,EntityType.VILLAGER,"villager");
        probe(source,destination,link,floor,Walkers.TYPE.get(),"walker");
    }

    private void probe(ServerLevel source,ServerLevel destination,AxisSeamLink link,int floor,EntityType<? extends Mob> type,String label){
        var e=type.create(source);
        if(e==null)return;
        double tryZ=0;
        for(double z:new double[]{29.5,30.5,31.5,27.5,34.5}){
            e.moveTo(-.36,floor+5,z,270,0);
            if(!source.noCollision(e,e.getBoundingBox().expandTowards(.7,0,0)))continue;
            e.moveTo(.24,floor+5,z,270,0);
            var ready=link.prepare(source.getServer(),e);
            if(ready.check()==AxisSeamLink.Check.READY){tryZ=z;break;}
        }
        if(tryZ==0){
            LOG.info("X0_MOB_FIXTURE no clear route type={}",label);
            return;
        }
        e.moveTo(-.36,floor+5,tryZ,270,0);
        e.setNoAi(true);
        e.setNoGravity(true);
        e.setPersistenceRequired();
        e.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.EMERALD,2));
        if(!source.addFreshEntity(e))return;
        sent.put(e.getUUID(),label);
        // Real collision/movement. The regular X0 crossing loop sees the old and new X.
        e.xo=e.getX();
        e.move(MoverType.SELF,new Vec3(.62,0,0));
        LOG.info("X0_MOB_FIXTURE pushed type={} uuid={} x={} emptyDestination={}",label,e.getUUID(),e.getX(),destination.players().isEmpty());
    }

    void arrived(ServerLevel origin,ServerLevel destination,Mob entity,UUID id){
        var label=sent.remove(id);
        if(label==null)return;
        entity.setNoGravity(false);
        entity.setNoAi(false);
        var hand=entity.getMainHandItem();
        LOG.info("X0_MOB_FIXTURE arrival type={} uuidUnchanged={} keptItem={} count={} sourceAbsent={} destinationPresent={} emptyDestination={}",
            label,id.equals(entity.getUUID()),hand.is(Items.EMERALD),hand.getCount(),origin.getEntity(id)==null,
            destination.getEntity(id)==entity,destination.players().isEmpty());
    }
}
