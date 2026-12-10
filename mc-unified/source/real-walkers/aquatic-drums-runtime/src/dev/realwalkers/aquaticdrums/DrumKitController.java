package dev.realwalkers.aquaticdrums;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid=AquaticDrums.ID, bus=EventBusSubscriber.Bus.GAME)
public final class DrumKitController {
    private static final String TAG="aquaticdrums.stage";
    private static final String HIT_PREFIX="aquaticdrums.hit.";
    private static final double KIT_VOXEL_M=1.0/64.0;
    private static final List<String> LOOP=List.of("kick","hi_hat","snare","ride",
        "kick","high_tom","mid_tom","floor_tom","snare","crash");
    private static final int IDLE_LIFETIME_TICKS=20*90;
    private static final double STRIKE_RANGE=3.5;
    private static final boolean TRACE=Boolean.getBoolean("aquaticdrums.trace");
    private static final Map<UUID,Kit> ACTIVE=new HashMap<>();
    private static final Map<UUID,Target> TARGETS=new HashMap<>();

    private record Geometry(double x,double y,double z,double diameter,float scale,
                            double fromX,double fromY,double fromZ,double toX,double toY,double toZ,Vec3 hit){
        Vec3 worldCenter(Vec3 anchor,double rotation){return world(anchor,rotation,x,y,z);}
        Vec3 hitCenter(Vec3 anchor,double rotation) {
            return world(anchor,rotation,hit.x,hit.y,hit.z);
        }
        AABB volume(Vec3 anchor,double rotation) {
            // Feet may end on a voxel centered at ground level. Test obstructions above the floor.
            double bottom=Math.max(0,fromY);
            Vec3 lo=world(anchor,rotation,fromX,bottom,fromZ);
            Vec3 hi=world(anchor,rotation,toX,toY,toZ);
            Vec3 a=world(anchor,rotation,fromX,bottom,toZ);
            Vec3 b=world(anchor,rotation,toX,toY,fromZ);
            return new AABB(Math.min(Math.min(a.x,b.x),Math.min(lo.x,hi.x)),lo.y,
                Math.min(Math.min(a.z,b.z),Math.min(lo.z,hi.z)),
                Math.max(Math.max(a.x,b.x),Math.max(lo.x,hi.x)),hi.y,
                Math.max(Math.max(a.z,b.z),Math.max(lo.z,hi.z)));
        }
    }
    private static final class Kit {
        final UUID owner;
        final ResourceKey<Level> dimension;
        final Vec3 anchor;
        final Vec3 eyeAtSummon;
        final List<UUID> entities=new ArrayList<>();
        final Map<String,Vec3> cuePositions=new HashMap<>();
        final Map<String,Vec3> padPositions=new HashMap<>();
        final Map<String,UUID> pieces=new HashMap<>();
        final Map<String,Pulse> pulses=new HashMap<>();
        final Vec3[] contacts=new Vec3[2];
        double rotation;
        final Cue[] notes=new Cue[DrumCueTiming.POOL];
        long start;
        long matchedCycle=-1;
        long expires;
        final String[] locked=new String[2];
        final boolean[] rim=new boolean[2];
        final long[] lease=new long[2],next=new long[2];
        final long[] last={Long.MIN_VALUE,Long.MIN_VALUE,Long.MIN_VALUE};
        boolean pedal;
        Kit(ServerPlayer p) {
            owner=p.getUUID();dimension=p.level().dimension();anchor=p.position();eyeAtSummon=p.getEyePosition();
            expires=p.level().getGameTime()+IDLE_LIFETIME_TICKS;
        }
    }
    private record Target(UUID owner,String key){}
    private static final class Cue {
        final UUID id;
        long serial=Long.MIN_VALUE;
        int tier=-1,anim=-1;
        Cue(UUID id){this.id=id;}
    }
    private record Pulse(long start,DrumImpact response){}
    private DrumKitController(){}

    // Lazy read: normal mod loading does not touch assets or world.
    private static final class Layout {
        static final Map<String,Geometry> PIECES=read();
        static Map<String,Geometry> read(){
            try(var stream=DrumKitController.class.getResourceAsStream("/assets/aquaticdrums/kit_rebuilt.json")){
                if(stream==null)throw new IllegalStateException("Drum kit geometry resource missing");
                var data=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),JsonObject.class)
                    .getAsJsonObject("pieces");
                Map<String,Geometry> map=new HashMap<>();
                for(var e:data.entrySet()){
                    var o=e.getValue().getAsJsonObject();var p=o.getAsJsonArray("center");
                    var lo=o.getAsJsonArray("from");var hi=o.getAsJsonArray("to");
                    var hit=o.getAsJsonArray("hit");
                    map.put(e.getKey(),new Geometry(p.get(0).getAsDouble(),p.get(1).getAsDouble(),
                        p.get(2).getAsDouble(),hit==null?0:o.get("diameter").getAsDouble(),o.get("scale").getAsFloat(),
                        lo.get(0).getAsDouble(),lo.get(1).getAsDouble(),lo.get(2).getAsDouble(),
                        hi.get(0).getAsDouble(),hi.get(1).getAsDouble(),hi.get(2).getAsDouble(),
                        hit==null?null:new Vec3(hit.get(0).getAsDouble(),hit.get(1).getAsDouble(),hit.get(2).getAsDouble())));
                }
                if(!map.keySet().containsAll(AquaticDrums.PAD_KEYS)
                    ||!map.keySet().containsAll(AquaticDrums.SUPPORT_KEYS))
                    throw new IllegalStateException("Incomplete drum kit");
                return Map.copyOf(map);
            }catch(Exception e){throw new IllegalStateException("Invalid drum kit geometry",e);}
        }
    }

    static Vec3 world(Vec3 anchor,double rotation,double x,double y,double z) {
        double c=Math.cos(rotation),s=Math.sin(rotation);
        double unit=KIT_VOXEL_M;
        return anchor.add((x*c+z*s)*unit,y*unit,(-x*s+z*c)*unit);
    }

    static void toggle(ServerPlayer p) {
        Kit previous=ACTIVE.get(p.getUUID());
        if(previous!=null) {
            clear(p.server,previous);
            p.displayClientMessage(Component.translatable("message.aquaticdrums.dismissed"),true);
            return;
        }
        summon(p,null);
    }

    // Explicit relocation only, not player-follow. Prior entities survive a failed placement.
    static void relocate(ServerPlayer p) {
        if(p.isSpectator()||!p.isAlive()||!p.getMainHandItem().is(AquaticDrums.STICK.get()))return;
        summon(p,ACTIVE.get(p.getUUID()));
    }

    private static void summon(ServerPlayer p,Kit previous) {
        ServerLevel level=p.serverLevel();
        Kit kit=new Kit(p);
        double rotation=-Math.toRadians(p.getYRot());
        kit.rotation=rotation;
        List<String> keys=new ArrayList<>(AquaticDrums.PAD_KEYS);
        keys.addAll(AquaticDrums.SUPPORT_KEYS);
        for(String key:keys) {
            Geometry geo=Layout.PIECES.get(key);
            AABB box=geo.volume(kit.anchor,rotation);
            if(!level.hasChunkAt(BlockPos.containing(box.minX,box.minY,box.minZ))
                || !level.hasChunkAt(BlockPos.containing(box.minX,box.minY,box.maxZ))
                || !level.hasChunkAt(BlockPos.containing(box.maxX,box.minY,box.minZ))
                || !level.hasChunkAt(BlockPos.containing(box.maxX,box.minY,box.maxZ))
                || level.getBlockCollisions(p,box).iterator().hasNext()) {
                p.displayClientMessage(Component.translatable("message.aquaticdrums.no_room"),true);
                return;
            }
        }
        // No block changes, no game-mode changes. Ten non-block item displays
        // plus eight selectable hits are one temporary kit keyed to its owner.
        boolean ok=true;
        for(String key:keys) {
            Geometry geo=Layout.PIECES.get(key);
            if(!spawnDisplay(level,kit,key,geo,rotation)) {ok=false;break;}
            if(AquaticDrums.PAD_KEYS.contains(key)
                && (!spawnHitbox(level,kit,key,geo,rotation) || !spawnGuide(level,kit,key,geo,rotation))) {
                ok=false;break;
            }
        }
        for(int i=0;ok&&i<kit.notes.length;i++)ok=spawnNote(level,kit,i);
        if(!ok) {
            clear(p.server,kit);
            p.displayClientMessage(Component.translatable("message.aquaticdrums.no_room"),true);
            return;
        }
        if(previous!=null)clear(p.server,previous);
        kit.start=level.getGameTime();
        ACTIVE.put(kit.owner,kit);
        kit.pedal=p.isShiftKeyDown();
        PacketDistributor.sendToPlayer(p,new DrumInput.Stage(true));
        if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA summon entities={} targets=8",kit.entities.size());
        p.displayClientMessage(Component.translatable("message.aquaticdrums.ready"),true);
    }

    private static ListTag floats(float... values) {
        var result=new ListTag();
        for(float v:values)result.add(FloatTag.valueOf(v));
        return result;
    }
    private static boolean spawnDisplay(ServerLevel level,Kit kit,String key,Geometry geo,double rotation) {
        Display.ItemDisplay display=EntityType.ITEM_DISPLAY.create(level);
        if(display==null)return false;
        var transform=new CompoundTag();
        transform.put("translation",floats(0f,0f,0f));
        transform.put("scale",floats(geo.scale,geo.scale,geo.scale));
        transform.put("left_rotation",floats(0f,(float)Math.sin(rotation/2),0f,(float)Math.cos(rotation/2)));
        transform.put("right_rotation",floats(0f,0f,0f,1f));
        var nbt=new CompoundTag();
        nbt.put("transformation",transform);
        nbt.putString("billboard","fixed");
        nbt.putString("item_display","none");
        nbt.putFloat("view_range",.65f);
        nbt.putFloat("width",3f);
        nbt.putFloat("height",2f);
        display.load(nbt);
        if(!display.getSlot(0).set(AquaticDrums.model(key)))return false;
        display.setPos(geo.worldCenter(kit.anchor,rotation));
        display.addTag(TAG);
        if(!level.addFreshEntity(display))return false;
        kit.entities.add(display.getUUID());
        kit.pieces.put(key,display.getUUID());
        return true;
    }
    private static boolean spawnHitbox(ServerLevel level,Kit kit,String key,Geometry geo,double rotation) {
        Interaction hit=EntityType.INTERACTION.create(level);
        if(hit==null)return false;
        var nbt=new CompoundTag();
        nbt.putFloat("width",(float)(geo.diameter*KIT_VOXEL_M));
        nbt.putFloat("height",key.equals("kick")?.10f:.075f);
        nbt.putBoolean("response",false);
        hit.load(nbt);
        Vec3 center=geo.hitCenter(kit.anchor,rotation);
        hit.setPos(center.add(0,key.equals("kick")?-.05:-.0375,0));
        kit.padPositions.put(key,center);
        hit.addTag(TAG);hit.addTag(HIT_PREFIX+key);
        if(!level.addFreshEntity(hit))return false;
        kit.entities.add(hit.getUUID());
        TARGETS.put(hit.getUUID(),new Target(kit.owner,key));
        return true;
    }

    // Each guide is one non-interactive vanilla display. It is slightly off center so
    // aiming at the pad stays unobstructed. The note lands on the rail by its real hit pad.
    private static CompoundTag visual(float sx,float sy,float sz,String billboard) {
        var data=new CompoundTag();
        var transform=new CompoundTag();
        transform.put("scale",floats(sx,sy,sz));
        transform.put("translation",floats(0,0,0));
        transform.put("left_rotation",floats(0,0,0,1));
        transform.put("right_rotation",floats(0,0,0,1));
        data.put("transformation",transform);
        data.putString("billboard",billboard);
        data.putFloat("width",2f);
        data.putFloat("height",2.5f);
        data.putFloat("view_range",.4f);
        var light=new CompoundTag();
        light.putInt("block",15);light.putInt("sky",15);
        data.put("brightness",light);
        return data;
    }

    private static boolean spawnGuide(ServerLevel level,Kit kit,String key,Geometry geo,double rotation) {
        Display.BlockDisplay guide=EntityType.BLOCK_DISPLAY.create(level);
        if(guide==null)return false;
        Vec3 pad=geo.hitCenter(kit.anchor,rotation);
        // Rails align to the center of the actual striking face. Lift only one modeled pixel.
        Vec3 rail=pad.add(-.006,KIT_VOXEL_M,-.006);
        Vec3 center=rail.add(.006,0,.006);
        kit.cuePositions.put(key,center);
        float runway=(float)DrumCueTiming.runway(Math.hypot(center.x-kit.eyeAtSummon.x,center.z-kit.eyeAtSummon.z),
            kit.eyeAtSummon.y-center.y);
        // Keep only a quiet guide in the same vertical space as the playable approach.
        var data=visual(.012f,runway+(float)KIT_VOXEL_M,.012f,"fixed");
        data.put("block_state",NbtUtils.writeBlockState(Blocks.WHITE_STAINED_GLASS.defaultBlockState()));
        guide.load(data);
        guide.setPos(rail);
        guide.addTag(TAG);
        if(!level.addFreshEntity(guide))return false;
        kit.entities.add(guide.getUUID());
        return true;
    }

    private static boolean spawnNote(ServerLevel level,Kit kit,int slot) {
        Display.ItemDisplay note=EntityType.ITEM_DISPLAY.create(level);
        if(note==null)return false;
        var data=visual(1f,1f,1f,"vertical");
        data.putInt("teleport_duration",2);
        data.putString("item_display","none");
        note.load(data);
        note.setPos(kit.cuePositions.get(LOOP.getFirst()));
        note.addTag(TAG);
        if(!level.addFreshEntity(note))return false;
        kit.notes[slot]=new Cue(note.getUUID());
        kit.entities.add(note.getUUID());
        return true;
    }

    private static String cueKey(long cycle){return LOOP.get((int)(cycle%LOOP.size()));}

    private static void updateCue(ServerPlayer p,Kit kit) {
        long elapsed=Math.max(0,p.level().getGameTime()-kit.start);
        long latest=DrumCueTiming.latestToPrepare(elapsed);
        for(long cycle=Math.max(0,latest-kit.notes.length+1);cycle<=latest;cycle++) {
            Cue cue=kit.notes[(int)(cycle%kit.notes.length)];
            if(!(p.serverLevel().getEntity(cue.id) instanceof Display.ItemDisplay note))continue;
            long frame=DrumCueTiming.age(elapsed,cycle);
            boolean active=frame>=0&&frame<DrumCueTiming.FALL+DrumCueTiming.HOLD;
            int tier=(int)(cycle%7), anim=(int)(Math.max(0,frame)/4%8);
            Vec3 base=kit.cuePositions.get(cueKey(cycle));
            double runway=DrumCueTiming.runway(Math.hypot(base.x-kit.eyeAtSummon.x,base.z-kit.eyeAtSummon.z),
                kit.eyeAtSummon.y-base.y);
            if(cue.serial!=cycle) {
                // Recycle slots 4 ticks early while invisible so the tracker doesn't
                // show a fish flying laterally across lanes between activations.
                note.getSlot(0).set(net.minecraft.world.item.ItemStack.EMPTY);
                cue.serial=cycle;cue.anim=-1;
                if(cue.tier!=tier) {
                    float scale=FishCue.displayScale(tier);
                    var data=new CompoundTag();
                    data.put("scale",floats(scale,scale,scale));
                    data.put("translation",floats(0,0,0));
                    data.put("left_rotation",floats(0,0,0,1));
                    data.put("right_rotation",floats(0,0,0,1));
                    var state=note.saveWithoutId(new CompoundTag());
                    state.put("transformation",data);
                    note.load(state);
                    cue.tier=tier;
                }
                note.setPos(base.add(0,runway+FishCue.tipOffset(tier),0));
                if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA fish tier={} cycle={}",tier,cycle);
            }
            if(!active) {
                if(cue.anim>=0) {
                    note.getSlot(0).set(net.minecraft.world.item.ItemStack.EMPTY);
                    cue.anim=-1;
                }
                continue;
            }
            if(cue.anim!=anim){note.getSlot(0).set(FishCue.stack(tier,anim));cue.anim=anim;}
            if(frame<=DrumCueTiming.FALL&&frame%2==0)
                note.setPos(base.add(0,runway*DrumCueTiming.remaining(frame)+FishCue.tipOffset(tier),0));
        }
    }

    @SubscribeEvent
    public static void manualStrike(AttackEntityEvent event) {
        Entity entity=event.getTarget();
        boolean byStick=event.getEntity().getMainHandItem().is(AquaticDrums.STICK.get());
        if(!entity.getTags().contains(TAG) && !byStick)return;
        if(entity.level().isClientSide && !entity.getTags().contains(TAG))return;
        // World interaction is consumed; only our explicit two-channel input can hit.
        event.setCanceled(true);
    }
    static boolean canCountInHere(ServerPlayer p){
        Kit kit=ACTIVE.get(p.getUUID());
        return kit==null||kit.dimension!=p.level().dimension()||p.position().distanceToSqr(kit.anchor)>4.0*4.0;
    }
    static void input(ServerPlayer p,DrumInput.Hand msg) {
        Kit k=ACTIVE.get(p.getUUID());
        int hand=msg.channel();
        if(k==null||hand<0||hand>2||p.isSpectator()||!p.isAlive()||
            k.dimension!=p.level().dimension()||!p.getMainHandItem().is(AquaticDrums.STICK.get()))return;
        long t=p.level().getGameTime();
        if(msg.action()==4&&hand<2){
            if(k.locked[0]!=null||k.locked[1]!=null||k.last[0]==t||k.last[1]==t||
                p.pick(STRIKE_RANGE,0,false).getType()!=net.minecraft.world.phys.HitResult.Type.MISS)return;
            Vec3 eye=p.getEyePosition(),end=eye.add(p.getLookAngle().scale(STRIKE_RANGE));
            for(UUID id:k.entities){
                Entity entity=p.serverLevel().getEntity(id);
                if(TARGETS.containsKey(id)&&entity!=null&&entity.getBoundingBox().clip(eye,end).isPresent())return;
            }
            k.last[0]=k.last[1]=t;k.expires=t+IDLE_LIFETIME_TICKS;
            p.serverLevel().playSound(null,p.getX(),p.getY(),p.getZ(),AquaticDrums.sound("stick_clack"),SoundSource.PLAYERS,.8f,1f);
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
            p.swing(net.minecraft.world.InteractionHand.OFF_HAND,true);
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA stick_clack tick={}",t);
            return;
        }
        if(hand==2){if(msg.action()==3&&msg.target()==0)strike(p,k,2,"kick",t);return;}
        if(msg.action()==3&&k.locked[hand]==null&&msg.target()>0&&msg.target()<AquaticDrums.PAD_KEYS.size()){
            String piece=AquaticDrums.PAD_KEYS.get(msg.target());
            for(UUID id:k.entities){
                Target target=TARGETS.get(id);
                var e=p.serverLevel().getEntity(id);
                if(target==null||!target.key.equals(piece)||e==null||!p.hasLineOfSight(e)||
                        e.distanceToSqr(p.getEyePosition())>STRIKE_RANGE*STRIKE_RANGE)continue;
                k.contacts[hand]=null;
                k.locked[hand]=piece;k.rim[hand]=false;k.lease[hand]=t+10;k.next[hand]=t+6;
                strike(p,k,hand,piece,t);break;
            }
            return;
        }
        if(msg.action()==0){k.locked[hand]=null;return;}
        if(msg.action()==2){if(k.locked[hand]!=null)k.lease[hand]=t+10;return;}
        if(msg.action()!=1||k.locked[hand]!=null)return;
        Entity hit=p.serverLevel().getEntity(msg.target());
        if(hit==null)return;
        Target target=TARGETS.get(hit.getUUID());
        if(target==null||!target.owner.equals(k.owner)||target.key.equals("kick")
            ||hit.distanceToSqr(p.getEyePosition())>STRIKE_RANGE*STRIKE_RANGE||!p.hasLineOfSight(hit))return;
        Vec3 eye=p.getEyePosition();
        Vec3 ray=eye.add(p.getLookAngle().scale(STRIKE_RANGE));
        var point=hit.getBoundingBox().inflate(.08).clip(eye,ray);
        if(point.isEmpty())return;
        var bounds=hit.getBoundingBox();
        Vec3 q=point.get(), surface=k.padPositions.get(target.key);
        Vec3 aim=p.getLookAngle();
        if(surface!=null&&Math.abs(aim.y)>.001){
            double dist=(surface.y-eye.y)/aim.y;
            if(dist>=0&&dist<=STRIKE_RANGE){
                Vec3 onHead=eye.add(aim.scale(dist));
                // Use where the stick reaches the playing surface, not the expanded box's near wall.
                var radius=bounds.getXsize()*.5;
                double dx=onHead.x-surface.x,dz=onHead.z-surface.z,extent=Math.hypot(dx,dz);
                q=extent<=radius||extent<1e-8?onHead:
                    surface.add(dx*radius/extent,0,dz*radius/extent);
            }
        }
        double radial=Math.hypot((q.x-hit.getX())/(bounds.getXsize()*.5),(q.z-hit.getZ())/(bounds.getZsize()*.5));
        k.contacts[hand]=q;
        k.rim[hand]=(target.key.equals("snare")||target.key.endsWith("_tom"))&&radial>=.70;
        k.locked[hand]=target.key;k.lease[hand]=t+10;k.next[hand]=t+6;
        strike(p,k,hand,target.key,t);
    }
    private static void strike(ServerPlayer p,Kit k,int channel,String piece,long t) {
        // Never more than one observable strike per channel in a single server tick.
        if(k.last[channel]==t)return;
        Vec3 at=k.padPositions.get(piece);
        if(at==null||p.position().distanceToSqr(at)>STRIKE_RANGE*STRIKE_RANGE)return;
        k.last[channel]=t;k.expires=t+IDLE_LIFETIME_TICKS;
        addImpact(k,piece,at,channel<2?k.contacts[channel]:null,t);
        long elapsed=Math.max(0,t-k.start),cycle=DrumCueTiming.judge(elapsed);
        if(cycle>=0&&piece.equals(cueKey(cycle))&&k.matchedCycle!=cycle){
            k.matchedCycle=cycle;
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA matched cue piece={} cycle={}",piece,cycle);
        }
        boolean rim=channel<2&&k.rim[channel];
        p.serverLevel().playSound(null,at.x,at.y,at.z,AquaticDrums.sound(rim?"rim_wood":piece),SoundSource.PLAYERS,
            rim?.78f:.9f,rim&&piece.endsWith("_tom")?.84f:1f);
        if(channel<2)p.swing(channel==0?net.minecraft.world.InteractionHand.MAIN_HAND:net.minecraft.world.InteractionHand.OFF_HAND,true);
        if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA manual hit piece={} channel={} tick={} rim={}",piece,channel,t,rim);
    }
    private static void addImpact(Kit kit,String piece,Vec3 center,Vec3 contact,long now) {
        Vec3 delta=contact==null?Vec3.ZERO:contact.subtract(center);
        double c=Math.cos(kit.rotation),s=Math.sin(kit.rotation);
        Geometry geo=Layout.PIECES.get(piece);
        DrumImpact response=DrumImpact.at(piece,delta.x*c-delta.z*s,delta.x*s+delta.z*c,
            geo.diameter*KIT_VOXEL_M*.5);
        kit.pulses.put(piece,new Pulse(now,response));
        if(piece.equals("kick"))kit.pulses.put("kick_pedal",new Pulse(now,response));
    }

    private static void tickImpacts(ServerLevel level,Kit kit,long now) {
        if(kit.pulses.isEmpty())return;
        var it=kit.pulses.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            String key=entry.getKey();
            Pulse pulse=entry.getValue();
            int age=(int)(now-pulse.start);
            if(age%2!=0&&age<DrumImpact.DURATION)continue;
            Entity e=level.getEntity(kit.pieces.get(key));
            if(e instanceof Display.ItemDisplay display)
                animateDisplay(display,Layout.PIECES.get(key),kit.rotation,key,pulse.response.sample(key,age));
            if(age>=DrumImpact.DURATION)it.remove();
        }
    }

    private static void animateDisplay(Display.ItemDisplay display,Geometry g,double yaw,String key,DrumImpact.Sample sample) {
        Quaternionf stage=new Quaternionf().rotateY((float)yaw);
        Quaternionf bend=new Quaternionf();
        if(sample.angle()!=0) bend.rotateAxis(sample.angle(),sample.axisX(),0,sample.axisZ());
        float scale=g.scale;
        float sy=scale,sz=scale;
        boolean kick=key.equals("kick");
        if(kick)sz*=1-sample.compression();else sy*=1-sample.compression();
        Vector3f shift=new Vector3f();
        if(sample.angle()!=0) {
            Vector3f pivot;
            if(key.equals("kick_pedal"))pivot=new Vector3f(0,
                (float)((g.fromY-g.y)*KIT_VOXEL_M),(float)((g.fromZ-g.z)*KIT_VOXEL_M));
            else pivot=new Vector3f((float)((g.hit.x-g.x)*KIT_VOXEL_M),
                (float)((g.hit.y-g.y)*KIT_VOXEL_M),(float)((g.hit.z-g.z)*KIT_VOXEL_M));
            shift.set(pivot).sub(bend.transform(new Vector3f(pivot)));
        } else if(sample.compression()!=0) {
            // Compress toward the shell's far edge, or its base, not about mid-air.
            if(kick)shift.z=(float)((g.toZ-g.z)*KIT_VOXEL_M*sample.compression());
            else shift.y=(float)((g.fromY-g.y)*KIT_VOXEL_M*sample.compression());
        }
        stage.transform(shift);
        Quaternionf turn=stage.mul(bend);
        var data=new CompoundTag();
        data.put("scale",floats(scale,sy,sz));
        data.put("translation",floats(shift.x,shift.y,shift.z));
        data.put("left_rotation",floats(turn.x,turn.y,turn.z,turn.w));
        data.put("right_rotation",floats(0,0,0,1));
        // Vanilla Display's synced transformation interpolates over two ticks.
        // Positions and Interaction entities do not move; only struck pieces are touched.
        var state=display.saveWithoutId(new CompoundTag());
        state.put("transformation",data);
        state.putInt("start_interpolation",0);
        state.putInt("interpolation_duration",2);
        display.load(state);
    }

    private static void tickControls(ServerPlayer p,Kit k){
        long t=p.level().getGameTime();
        boolean pedal=p.isShiftKeyDown();
        if(pedal&&!k.pedal)strike(p,k,2,"kick",t);
        k.pedal=pedal;
        for(int h=0;h<2;h++){
            String piece=k.locked[h];
            if(piece==null)continue;
            if(t>k.lease[h]){k.locked[h]=null;continue;}
            if(t>=k.next[h]){
                // Camera motion is deliberately not consulted after the initial hit.
                strike(p,k,h,piece,t);k.next[h]=t+4;
            }
        }
    }
    private static void clear(net.minecraft.server.MinecraftServer server,Kit kit) {
        boolean removed=ACTIVE.remove(kit.owner,kit);
        ServerPlayer player=server.getPlayerList().getPlayer(kit.owner);
        if(removed&&player!=null)PacketDistributor.sendToPlayer(player,new DrumInput.Stage(false));
        if(TRACE)com.mojang.logging.LogUtils.getLogger().info("DRUM_QA cleanup known_entities={}",kit.entities.size());
        ServerLevel world=server.getLevel(kit.dimension);
        for(UUID id:kit.entities) {
            TARGETS.remove(id);
            Entity e=world==null?null:world.getEntity(id);
            if(e!=null && e.getTags().contains(TAG))e.discard();
        }
    }
    @SubscribeEvent
    public static void removeStale(EntityJoinLevelEvent event) {
        if(!event.getLevel().isClientSide && event.loadedFromDisk()
            && event.getEntity().getTags().contains(TAG)) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer p) {
            DrumSummonRhythm.reset(p.getUUID());
            Kit kit=ACTIVE.get(p.getUUID());
            if(kit!=null)clear(p.server,kit);
        }
    }
    @SubscribeEvent
    public static void cleanup(ServerTickEvent.Post event) {
        var server=event.getServer();
        if(ACTIVE.isEmpty())return;
        for(Kit kit:List.copyOf(ACTIVE.values())){
            ServerPlayer p=server.getPlayerList().getPlayer(kit.owner);
            if(p==null||!p.isAlive()||p.level().dimension()!=kit.dimension
                ||!p.getMainHandItem().is(AquaticDrums.STICK.get())||p.level().getGameTime()>kit.expires||p.position().distanceToSqr(kit.anchor)>16*16)
                clear(server,kit);
            else { updateCue(p,kit);tickControls(p,kit);tickImpacts(p.serverLevel(),kit,p.level().getGameTime()); }
        }
    }
    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        for(Kit kit:List.copyOf(ACTIVE.values())) clear(event.getServer(),kit);
    }
}
