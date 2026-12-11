package dev.realwalkers;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.joml.Vector3d;
import org.slf4j.LoggerFactory;
import java.util.*;

/** Isolated, opt-in occupied ship combat stress fixture. No invulnerable flag, no scripted attack animation. */
@EventBusSubscriber(modid="realwalkers")
public final class DeckCombatQa {
    public static final boolean ENABLED=Boolean.getBoolean("realwalkers.deckCombatQa");
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("deck_combat_qa");
    private static final int COUNT=16;
    private static final String TAG="realwalkers_deck_combat_qa";
    private static final Map<UUID,Soldier> soldiers=new LinkedHashMap<>();
    private static ServerSubLevel ship;
    private static long hits,preventedDeaths;
    private static long lastReport;
    private static final class Soldier {
        Walker npc;
        final int team;
        Object attack;
        Soldier(Walker npc,int team){this.npc=npc;this.team=team;}
    }
    public static void start(ServerSubLevel hull,List<BlockPos> cells){
        if(!ENABLED)return;
        if(!soldiers.isEmpty())throw new IllegalStateException("combat QA already active");
        if(!Duel.ENABLED||!Duel.initialize())throw new IllegalStateException("deck combat requires real Better Combat and Better Mob Combat native adapter");
        var level=hull.getLevel();
        var bounds=hull.getPlot().getBoundingBox();
        double cx=(bounds.minX()+bounds.maxX()+1)*.5,cz=(bounds.minZ()+bounds.maxZ()+1)*.5;
        var slots=new ArrayList<BlockPos>();
        for(var p:cells){
            if(Math.abs(p.getX()+.5-cx)>7||Math.abs(p.getZ()+.5-cz)>10)continue;
            if(!level.getBlockState(p).isFaceSturdy(level,p,Direction.UP)
               ||!level.getBlockState(p.above()).getCollisionShape(level,p.above()).isEmpty()
               ||!level.getBlockState(p.above(2)).getCollisionShape(level,p.above(2)).isEmpty())continue;
            slots.add(p.above());
        }
        slots.sort(Comparator.comparingDouble(p->Math.abs(p.getY()-bounds.minY()-2)*100+Math.abs(p.getX()+.5-cx)+Math.abs(p.getZ()+.5-cz)));
        var picked=new ArrayList<BlockPos>();
        for(var slot:slots){
            if(picked.stream().anyMatch(a->a.distSqr(slot)<4))continue;
            picked.add(slot);
            if(picked.size()==COUNT)break;
        }
        if(picked.size()!=COUNT)throw new IllegalStateException("insufficient real deck spawn slots "+picked.size());
        ship=hull;hits=preventedDeaths=0;lastReport=level.getGameTime();
        try{
            for(int i=0;i<COUNT;i++){
                int team=i%2;
                var npc=Walkers.TYPE.get().create(level);
                if(npc==null)throw new IllegalStateException("walker creation failed");
                var p=picked.get(i);
                var world=hull.logicalPose().transformPosition(new Vector3d(p.getX()+.5,p.getY()+.05,p.getZ()+.5));
                npc.moveTo(world.x,world.y,world.z,team==0?90:-90,0);
                npc.setPersistenceRequired();
                var resistance=npc.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                if(resistance!=null)resistance.setBaseValue(.8);
                npc.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION,-1,2,false,false));
                npc.addTag(TAG);
                npc.assignSocial(team==0?"battle_a":"battle_b","steady");
                npc.setCustomName(Component.literal((team==0?"Blue ":"Red ")+(i/2+1)));
                npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(i%4<2?Items.IRON_SWORD:Items.IRON_AXE));
                npc.setItemSlot(EquipmentSlot.HEAD,new ItemStack(team==0?Items.IRON_HELMET:Items.GOLDEN_HELMET));
                npc.setItemSlot(EquipmentSlot.CHEST,new ItemStack(team==0?Items.IRON_CHESTPLATE:Items.GOLDEN_CHESTPLATE));
                npc.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.LEATHER_LEGGINGS));
                npc.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
                for(var slot:EquipmentSlot.values())npc.setDropChance(slot,0);
                if(!Duel.weaponEligible(npc)||!level.addFreshEntity(npc))throw new IllegalStateException("native combat eligibility or spawn failed");
                npc.journeyCombatVisual(true);
                soldiers.put(npc.getUUID(),new Soldier(npc,team));
            }
        }catch(RuntimeException e){for(var s:soldiers.values())s.npc.discard();soldiers.clear();ship=null;throw e;}
        LOG.info("DECK_COMBAT_READY count={} hull={} nativeBetterCombat=true invulnerable=false",soldiers.size(),hull.getUniqueId());
    }
    public static boolean step(Walker npc){
        if(!ENABLED)return false;
        var self=soldiers.get(npc.getUUID());
        if(self==null||self.npc!=npc)return false;
        if(ship==null||npc.level()!=ship.getLevel())return true;
        if(npc.getHealth()<npc.getMaxHealth()*.5f)npc.setHealth(npc.getMaxHealth());
        var bounds=ship.getPlot().getBoundingBox();
        var local=ship.logicalPose().transformPositionInverse(new Vector3d(npc.getX(),npc.getY(),npc.getZ()));
        double cx=(bounds.minX()+bounds.maxX()+1)*.5,cz=(bounds.minZ()+bounds.maxZ()+1)*.5;
        // Steer away from the hull perimeter using ordinary mob movement, not position resets.
        if(Math.abs(local.x-cx)>8||Math.abs(local.z-cz)>12){
            var safe=ship.logicalPose().transformPosition(new Vector3d(cx,local.y,cz));
            npc.setTarget(null);npc.getMoveControl().setWantedPosition(safe.x,safe.y,safe.z,1.0);return true;
        }
        var foe=soldiers.values().stream().filter(s->s.team!=self.team&&s.npc.isAlive()&&s.npc.level()==npc.level())
            .min(Comparator.comparingDouble(s->npc.distanceToSqr(s.npc))).orElse(null);
        if(foe==null)return true;
        npc.setTarget(foe.npc);
        self.attack=Duel.battlePending(npc);
        boolean aimed=npc.aimForNativeAttack(foe.npc);
        if(self.attack!=null){npc.getMoveControl().setWantedPosition(npc.getX(),npc.getY(),npc.getZ(),0);}
        else if(aimed&&Duel.inRange(npc,foe.npc)&&Duel.canContact(npc,foe.npc)){
            npc.getMoveControl().setWantedPosition(npc.getX(),npc.getY(),npc.getZ(),0);
            Duel.requestAttack(npc,foe.npc);self.attack=Duel.nativePending(npc,null);
        }else{
            npc.getMoveControl().setWantedPosition(foe.npc.getX(),foe.npc.getY(),foe.npc.getZ(),.9);
        }
        return true;
    }
    @SubscribeEvent public static void damage(LivingIncomingDamageEvent e){
        if(!ENABLED)return;
        var victim=soldiers.get(e.getEntity().getUUID());
        var attacker=e.getSource().getEntity();
        var a=attacker==null?null:soldiers.get(attacker.getUUID());
        if(victim==null&&a==null)return;
        if(victim==null||a==null||a.team==victim.team){e.setCanceled(true);return;}
        if(e.getAmount()>0){
            hits++;
            // Replenish before a lethal strike; preserve ordinary hurt feedback and knockback.
            if(victim.npc.getHealth()<e.getAmount()+2)victim.npc.setHealth(victim.npc.getMaxHealth());
            e.setAmount(Math.min(e.getAmount(),victim.npc.getMaxHealth()-1));
        }
    }
    @SubscribeEvent public static void death(LivingDeathEvent e){
        if(ENABLED&&soldiers.containsKey(e.getEntity().getUUID())){
            e.setCanceled(true);e.getEntity().setHealth(e.getEntity().getMaxHealth());preventedDeaths++;
        }
    }
    public static void sample(ServerSubLevel hull){
        if(!ENABLED)return;
        if(ship!=hull||soldiers.size()!=COUNT)throw new IllegalStateException("crew/hull identity mismatch");
        int attached=0;
        for(var s:soldiers.values()){
            if(!s.npc.isAlive()||s.npc.level()!=hull.getLevel())throw new IllegalStateException("crew lost "+s.npc.getUUID()+" health="+s.npc.getHealth()+" removed="+s.npc.isRemoved()+" reason="+s.npc.getRemovalReason()+" world="+s.npc.level().dimension().location()+" pos="+s.npc.position());
            if(Sable.HELPER.getTrackingSubLevel(s.npc)==hull)attached++;
        }
        long tick=hull.getLevel().getGameTime();
        if(tick-lastReport>=100){
            LOG.info("DECK_COMBAT_SAMPLE alive={} tracked={} hits={} preventedDeaths={} dimension={}",soldiers.size(),attached,hits,preventedDeaths,hull.getLevel().dimension().location());
            lastReport=tick;
        }
    }
    public static boolean owns(Entity entity){return ENABLED&&soldiers.containsKey(entity.getUUID());}
    public static long hits(){return hits;}
    public record Member(UUID id,Vec3 position,Vec3 velocity,float yaw,float pitch){}
    public static final class Transfer {
        final ServerSubLevel source,target;
        final Vec3 offset;
        final List<Member> members;
        final List<Member> moved=new ArrayList<>();
        Transfer(ServerSubLevel source,ServerSubLevel target,Vec3 offset,List<Member> members){
            this.source=source;this.target=target;this.offset=offset;this.members=members;
        }
        public void commit(){
            if(!ENABLED)return;
            for(var member:members){
                move(member,target,member.position.add(offset));moved.add(member);
            }
            ship=target;
            LOG.info("DECK_COMBAT_TRANSFER count={} hull={} target={} preservedUUIDs=true",moved.size(),target.getUniqueId(),target.getLevel().dimension().location());
        }
        public boolean rollback(){
            if(!ENABLED)return true;
            boolean ok=true;
            for(int i=moved.size()-1;i>=0;i--){
                var m=moved.get(i);
                try{move(m,source,m.position);}catch(RuntimeException ex){LOG.error("DECK_COMBAT_ROLLBACK_FAIL "+m.id,ex);ok=false;}
            }
            if(ok)ship=source;
            return ok;
        }
        private static void move(Member m,ServerSubLevel to,Vec3 pos){
            var soldier=soldiers.get(m.id);
            var current=soldier.npc;
            var level=to.getLevel();
            var result=current.changeDimension(new DimensionTransition(level,pos,m.velocity,m.yaw,m.pitch,DimensionTransition.DO_NOTHING));
            if(!(result instanceof Walker moved)||moved.level()!=level||!moved.getUUID().equals(m.id))
                throw new IllegalStateException("native NPC migration failed "+m.id);
            soldier.npc=moved;soldier.attack=null;
            moved.setTarget(null);moved.setDeltaMovement(m.velocity);moved.journeyCombatVisual(true);
            ((EntityMovementExtension)(Object)moved).sable$setTrackingSubLevel(to);
        }
    }
    public static Transfer plan(ServerSubLevel source,ServerSubLevel target,Vec3 offset){
        if(!ENABLED)return new Transfer(source,target,offset,List.of());
        sample(source);
        var members=new ArrayList<Member>();
        for(var s:soldiers.values()){
            var n=s.npc;
            if(Sable.HELPER.getTrackingSubLevel(n)!=source&&Sable.HELPER.getLastTrackingSubLevel(n)!=source)
                throw new IllegalStateException("crew not on source hull "+n.getUUID());
            var dest=n.position().add(offset);
            if(target.getLevel().getEntity(n.getUUID())!=null||!target.getLevel().hasChunkAt(BlockPos.containing(dest)))
                throw new IllegalStateException("crew destination unavailable "+n.getUUID());
            members.add(new Member(n.getUUID(),n.position(),n.getDeltaMovement(),n.getYRot(),n.getXRot()));
        }
        return new Transfer(source,target,offset,List.copyOf(members));
    }
    private DeckCombatQa(){}
}
