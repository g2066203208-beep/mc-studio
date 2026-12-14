package dev.realwalkers.blessing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import org.joml.Vector3d;
import org.joml.Vector3f;
import dev.leo.sableplayerragdoll.api.RagdollAPI;
import dev.leo.sableplayerragdoll.block.entity.RagdollPartBlockEntity;
import dev.leo.sableplayerragdoll.mob.MobRagdollSourceRecovery;
import dev.leo.sableplayerragdoll.mob.block.entity.MobRagdollPartBlockEntity;
import dev.leo.sableplayerragdoll.physics.RagdollSessionManager;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;

/** 0.8.1 adapter. Applies forces to the selected physical limb; normal actors are never moved. */
final class SableRagdollLeads {
    private record Body(UUID actor, UUID assembly, UUID part, BlockPos localAnchor, boolean player) {}
    private record Lead(UUID holder, ResourceKey<Level> dimension, Body body, boolean spent, Vec3 lastPoint) {}
    private static final DustParticleOptions ROPE_TRACE = new DustParticleOptions(new Vector3f(.50f,.34f,.19f),.42f);
    private static final Map<UUID,Lead> LINES = new HashMap<>();
    private static MinecraftServer ownerServer;
    private SableRagdollLeads() {}

    static void click(ServerPlayer holder, RightClickBlock e) {
        ServerLevel level=holder.serverLevel();
        if (holder.isSpectator() || holder.isPassenger() || RagdollAPI.isRagdolled(holder)) return;
        var block=level.getBlockEntity(e.getPos());
        Body body;
        if (block instanceof RagdollPartBlockEntity b && !b.isCorpse()) {
            var id=b.ragdollIdentity();
            if (!id.known() || id.severed() || id.owner()==null || id.limb()==null) return;
            var plot=SubLevelContainer.getContainer(level);
            if (plot==null || !(plot.getSubLevel(id.owner()) instanceof ServerSubLevel root)) return;
            UUID actor=RagdollSessionManager.getPlayerId(root);
            if (actor==null) return;
            body=new Body(actor,id.owner(),id.limb(),e.getPos().immutable(),true);
        } else if (block instanceof MobRagdollPartBlockEntity b) {
            var id=b.ragdollIdentity();
            UUID actor=b.sourceEntityId();
            if (actor==null || !id.known() || id.severed() || id.owner()==null || id.limb()==null) return;
            body=new Body(actor,id.owner(),id.limb(),e.getPos().immutable(),false);
        } else return;
        if (!checkSession(level,body)) return;
        var part=resolve(level,body);
        if (part==null) return;
        var point=worldPoint(part,body.localAnchor);
        if (!RagdollTetherPolicy.canAttach(holder.getEyePosition().distanceTo(point),0)) return;
        bindServer(level.getServer());
        var lead=LINES.get(body.actor);
        if (lead!=null) {
            if (lead.holder.equals(holder.getUUID()) && lead.body.assembly.equals(body.assembly)
                && holder.isShiftKeyDown() && e.getItemStack().isEmpty()) {
                LINES.remove(body.actor);
                refund(level.getServer(),lead);
                consume(e);
            }
            return;
        }
        if (body.actor.equals(holder.getUUID()) || !e.getItemStack().is(Items.LEAD)
            || !level.mayInteract(holder,BlockPos.containing(point))) return;
        int held=(int)LINES.values().stream().filter(l->l.holder.equals(holder.getUUID())).count();
        if (!RagdollTetherPolicy.canAttach(holder.getEyePosition().distanceTo(point),held)) return;
        if (!RigidBodyHandle.of(part).isValid()) return;
        boolean spent=!holder.getAbilities().instabuild;
        if (spent) e.getItemStack().shrink(1);
        LINES.put(body.actor,new Lead(holder.getUUID(),level.dimension(),body,spent,point));
        consume(e);
    }

    private static void consume(RightClickBlock e) {
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
    }

    private static void bindServer(MinecraftServer s) {
        if (ownerServer!=s) { LINES.clear();ownerServer=s; }
    }

    static void tick(MinecraftServer s) {
        bindServer(s);
        var it=LINES.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            var l=entry.getValue();
            var level=s.getLevel(l.dimension);
            var holder=s.getPlayerList().getPlayer(l.holder);
            var part=level==null?null:resolve(level,l.body);
            if (holder==null || !holder.isAlive() || holder.isRemoved() || holder.isSpectator()
                    || holder.serverLevel()!=level || part==null || !checkSession(level,l.body)
                    || RagdollAPI.isRagdolled(holder)) {
                it.remove();refund(s,l);continue;
            }
            var point=worldPoint(part,l.body.localAnchor);
            var hand=holder.position().add(0,holder.getBbHeight()*.67,0);
            var direction=new Vector3d(hand.x-point.x,hand.y-point.y,hand.z-point.z);
            var handle=RigidBodyHandle.of(part);
            double distance=direction.length();
            if (!handle.isValid() || RagdollTetherPolicy.mustRelease(distance)) {
                it.remove();refund(s,l);continue;
            }
            if (distance>RagdollTetherPolicy.SLACK) {
                direction.div(distance);
                double dv=RagdollTetherPolicy.deltaSpeed(distance,handle.getLinearVelocity().dot(direction));
                double mass=part.getMassTracker().getMass();
                if (dv>0 && Double.isFinite(mass) && mass>0) {
                    handle.applyLinearImpulse(direction.mul(mass*dv));
                }
            }
            if (s.getTickCount()%4==0) {
                // An inexpensive, visible attachment trace follows the real limb. Physics never
                // depends on this effect; the line remains physically slack at close distance.
                int pieces=Math.clamp((int)(distance*2.5),2,20);
                for (int i=1;i<pieces;i++) {
                    double t=(double)i/pieces;
                    Vec3 p=point.lerp(hand,t);
                    double sag=Math.min(.23,Math.max(0,RagdollTetherPolicy.SLACK-distance)*.16);
                    level.sendParticles(ROPE_TRACE,p.x,p.y-sag*4*t*(1-t),p.z,1,0,0,0,0);
                }
            }
            entry.setValue(new Lead(l.holder,l.dimension,l.body,l.spent,point));
        }
    }

    private static boolean checkSession(ServerLevel level,Body b) {
        if (level==null) return false;
        if (b.player) {
            var p=level.getServer().getPlayerList().getPlayer(b.actor);
            var root=RagdollSessionManager.activeRagdollForPlayer(level,b.actor);
            return p!=null && p.isAlive() && p.serverLevel()==level && RagdollAPI.isRagdolled(p)
                && root!=null && b.assembly.equals(root.getUniqueId());
        }
        return level.getEntity(b.actor) instanceof LivingEntity actor && actor.isAlive()
            && !(actor instanceof ServerPlayer) && MobRagdollSourceRecovery.active(actor)
            && MobRagdollSourceRecovery.matches(actor,b.assembly);
    }

    private static ServerSubLevel resolve(ServerLevel level,Body b) {
        var plot=SubLevelContainer.getContainer(level);
        if (plot==null || !(plot.getSubLevel(b.part) instanceof ServerSubLevel part)) return null;
        var block=level.getBlockEntity(b.localAnchor);
        var id=block instanceof RagdollPartBlockEntity p && !p.isCorpse() ? p.ragdollIdentity()
            : block instanceof MobRagdollPartBlockEntity m ? m.ragdollIdentity() : null;
        return id!=null && !id.severed() && b.assembly.equals(id.owner()) && b.part.equals(id.limb()) ? part : null;
    }

    private static Vec3 worldPoint(ServerSubLevel part,BlockPos anchor) {
        var p=part.logicalPose().transformPosition(new Vector3d(anchor.getX()+.5,anchor.getY()+.5,anchor.getZ()+.5));
        return new Vec3(p.x,p.y,p.z);
    }

    private static void refund(MinecraftServer s,Lead lead) {
        if (!lead.spent) return;
        var holder=s.getPlayerList().getPlayer(lead.holder);
        var stack=new ItemStack(Items.LEAD);
        if (holder!=null && !holder.isRemoved()) {
            if (!holder.addItem(stack)) holder.drop(stack,false);
        } else {
            var level=s.getLevel(lead.dimension);
            var p=lead.lastPoint;
            if (level!=null && level.isLoaded(BlockPos.containing(p))) level.addFreshEntity(new ItemEntity(level,p.x,p.y,p.z,stack));
        }
    }

    static void logout(ServerPlayer holder) {
        if (holder.serverLevel().getServer()!=ownerServer) return;
        var it=LINES.values().iterator();
        while (it.hasNext()) {
            var line=it.next();
            if (line.holder.equals(holder.getUUID())) {
                it.remove();
                if (line.spent) {
                    var stack=new ItemStack(Items.LEAD);
                    if (!holder.addItem(stack)) holder.drop(stack,false);
                }
            }
        }
    }

    static void clear(MinecraftServer s) {
        if (s!=ownerServer) return;
        for (var line:LINES.values()) refund(s,line);
        LINES.clear();
        ownerServer=null;
    }
}
