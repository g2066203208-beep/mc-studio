package dev.realwalkers.statue;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Persistent decorative geometry; never spawns or imitates a real network player. */
public final class ProxyStatueEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> APPEARANCE = SynchedEntityData.defineId(
        ProxyStatueEntity.class, EntityDataSerializers.COMPOUND_TAG);
    

    public ProxyStatueEntity(EntityType<? extends ProxyStatueEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(APPEARANCE, new CompoundTag());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(APPEARANCE, tag.getCompound("GodoneProxyStatue").copy());
        setNoGravity(true);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("GodoneProxyStatue", entityData.get(APPEARANCE).copy());
    }

    public void configure(String faction, UUID proxy, String name, boolean slim, GameProfile live) {
        CompoundTag prior = entityData.get(APPEARANCE);
        CompoundTag next = new CompoundTag();
        next.putString("Faction", faction);
        next.putUUID("Proxy", proxy);
        next.putString("Name", name);
        next.putBoolean("Slim", slim);
        if (prior.hasUUID("Proxy") && proxy.equals(prior.getUUID("Proxy"))) {
            next.putString("Textures", prior.getString("Textures"));
            next.putString("Signature", prior.getString("Signature"));
        }
        if (live != null && proxy.equals(live.getId())) {
            for (Property property : live.getProperties().get("textures")) {
                String value = property.value(), signature = property.signature();
                if (value.length() <= 8192 && signature != null && !signature.isBlank() && signature.length() <= 2048) {
                    next.putString("Textures", value);
                    next.putString("Signature", signature);
                    break;
                }
            }
        }
        if (!next.equals(prior)) entityData.set(APPEARANCE, next);
    }

    public UUID proxyId() {
        CompoundTag appearance = entityData.get(APPEARANCE);
        return appearance.hasUUID("Proxy") ? appearance.getUUID("Proxy") : getUUID();
    }

    public String faction() { return entityData.get(APPEARANCE).getString("Faction"); }

    public boolean slim() { return entityData.get(APPEARANCE).getBoolean("Slim"); }

    public GameProfile skinProfile() {
        CompoundTag appearance = entityData.get(APPEARANCE);
        String name = appearance.getString("Name");
        if (!name.matches("[A-Za-z0-9_]{1,16}")) name = "GodoneProxy";
        GameProfile profile = new GameProfile(proxyId(), name);
        String value = appearance.getString("Textures");
        String signature = appearance.getString("Signature");
        if (!value.isBlank() && value.length() <= 8192 && !signature.isBlank() && signature.length() <= 2048) {
            profile.getProperties().put("textures", new Property("textures", value, signature));
        }
        return profile;
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && (tickCount & 31) == 0 && ProxyStatuePlacement.isStaleDisplay(this)) discard();
    }

    @Override public void move(MoverType type, Vec3 motion) { }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 192.0 * 192.0; }
}
