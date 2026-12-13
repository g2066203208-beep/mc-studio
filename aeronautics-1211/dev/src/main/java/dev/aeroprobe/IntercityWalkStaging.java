package dev.aeroprobe;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.Comparator;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Temporarily stage a real walker at the surveyed line before recording. */
@EventBusSubscriber(modid="aeroprobe")
public final class IntercityWalkStaging {
    private static final boolean ON="walk".equals(System.getProperty("realwalkers.intercityTiming",""))
            &&Boolean.getBoolean("realwalkers.intercityStageWalk");
    private static final Path MANIFEST=Path.of("evidence/intercity-travel-approved.json");
    private static final Path RESULT=Path.of("evidence/intercity-timing-walk-result.txt");
    private static final Path STOP=Path.of(".intercity-walk-recording-finished");
    private static ServerPlayer p;
    private static Vec3 old;
    private static GameType gm;
    private static float oldYaw,oldPitch;
    private static boolean oldFly,oldMayFly,oldInvuln;
    private static long oldClock,oldGame;
    private static boolean oldDaylight,oldKeepInventory;
    private static float oldHealth,oldSaturation,oldExhaustion;
    private static int oldFood;
    private static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static ItemStack[] formerArmor;
    private static volatile boolean readyClose;
    private static boolean attempted;
    private static ChunkPos pin;
    private static long releaseTick;
    private static final TicketType<ChunkPos> START_PIN=TicketType.create("intercity_walk_start", Comparator.comparingLong(ChunkPos::toLong));
    private static void release(ServerLevel w){
        if(pin!=null)w.getChunkSource().removeRegionTicket(START_PIN,pin,2,pin);
        pin=null;
    }
    @SubscribeEvent public static void stage(ServerTickEvent.Post event){
        if(!ON||readyClose)return;
        var s=event.getServer();var l=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<210||
           l.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        if(Files.isRegularFile(STOP)){release(l);restore(l);readyClose=true;return;}
        if(pin!=null&&attempted&&s.getTickCount()>=releaseTick)release(l);
        if(Boolean.getBoolean("realwalkers.intercityRecoverWalkKit")&&!Files.isRegularFile(Path.of("evidence/intercity-walk-items-recovered.txt")))return;
        if(attempted||!Files.isRegularFile(MANIFEST)||!Files.isRegularFile(Path.of(".intercity-walk-stage"))||
            Files.isRegularFile(RESULT))return;
        try{
            var j=JsonParser.parseString(Files.readString(MANIFEST)).getAsJsonObject();
            if(!j.get("pavement_continuity_verified").getAsBoolean())throw new IllegalArgumentException("walk has no surface clearance evidence");
            var a=j.getAsJsonArray("route").get(0).getAsJsonArray();
            int x=a.get(1).getAsInt(),z=a.get(2).getAsInt(),half=a.get(3).getAsInt();
            if(x<-4092||x>-4083||z<12465||z>12472||half<182||half>210)throw new IllegalArgumentException("line isn't outside Qicheng south gate");
            if(l.getChunkSource().getChunkNow(x>>4,z>>4)==null){
                if(pin==null){pin=new ChunkPos(x>>4,z>>4);l.getChunkSource().addRegionTicket(START_PIN,pin,2,pin);}
                return;
            }
            var sp=s.getPlayerList().getPlayers().getFirst();
            if(sp.isPassenger()||sp.serverLevel()!=l||!sp.isAlive())return;
            attempted=true;releaseTick=s.getTickCount()+50;
            p=sp;old=p.position();oldYaw=p.getYRot();oldPitch=p.getXRot();gm=p.gameMode.getGameModeForPlayer();
            var ab=p.getAbilities();oldFly=ab.flying;oldMayFly=ab.mayfly;oldInvuln=ab.invulnerable;
            oldClock=l.getDayTime();oldGame=l.getGameTime();
            l.setDayTime(1000);
            p.setGameMode(GameType.SURVIVAL);
            p.connection.teleport(x+.5,1+half/2.0,z+.5,0,12);
            LogUtils.getLogger().info("Intercity test player staged before timing at {}, {}.",x,z);
        }catch(Exception ex){attempted=true;LogUtils.getLogger().error("Intercity start line was not staged",ex);}
    }
    private static void restore(ServerLevel l){
        if(p==null)return;
        p.setGameMode(gm);
        var ab=p.getAbilities();ab.flying=oldFly;ab.mayfly=oldMayFly;ab.invulnerable=oldInvuln;p.onUpdateAbilities();
        p.connection.teleport(old.x,old.y,old.z,oldYaw,oldPitch);
        l.setDayTime(oldClock+Math.max(0,l.getGameTime()-oldGame));
        var s=l.getServer();
        s.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(oldDaylight,s);
        s.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(oldKeepInventory,s);
        if(formerArmor!=null)for(int i=0;i<4;i++)p.setItemSlot(ARMOR[i],formerArmor[i]);
        if(p.isAlive())p.setHealth(oldHealth);
        var food=p.getFoodData();food.setFoodLevel(oldFood);food.setSaturation(oldSaturation);food.setExhaustion(oldExhaustion);
        p=null;
    }
    @SubscribeEvent public static void onServerStop(ServerStoppingEvent e){if(ON){release(e.getServer().overworld());restore(e.getServer().overworld());}}
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Close{
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(ON&&readyClose)net.minecraft.client.Minecraft.getInstance().stop();
        }
    }
}
