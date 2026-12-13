package dev.aeroprobe;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.UUID;
import java.util.Comparator;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Setup a native covered wagon before timing. The timed ride uses input and native physics. */
@EventBusSubscriber(modid="aeroprobe")
public final class IntercityWagonStaging {
    private static final boolean ON="wagon".equals(System.getProperty("realwalkers.intercityTiming",""))
        &&Boolean.getBoolean("realwalkers.intercityStageWagon");
    private static final Path MANIFEST=Path.of("evidence/intercity-travel-approved.json"), WALK=Path.of("evidence/intercity-timing-walk-result.txt"),
      STAGE=Path.of(".intercity-wagon-stage"), RECORD=Path.of(".intercity-timing-wagon"), STOP=Path.of(".intercity-wagon-recording-finished"),
      BUILT=Path.of("evidence/intercity-native-wagon-staged.txt");
    private static ServerPlayer p;
    private static Entity cart;
    private static Vec3 old;
    private static float oldYaw,oldPitch;
    private static GameType formerMode;
    private static boolean oldFly,oldMayFly,oldInvuln,attempted,started;
    private static long oldDay,oldTick;
    private static boolean oldDaylight,oldKeepInventory;
    private static float oldHealth,oldSaturation,oldExhaustion;
    private static int oldFood;
    private static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static ItemStack[] formerArmor;
    private static volatile boolean readyClose;
    private static ItemStack hand;
    private static Item whip;
    private static ChunkPos pin;
    private static long releaseTick;
    private static final TicketType<ChunkPos> START_PIN=TicketType.create("intercity_wagon_start", Comparator.comparingLong(ChunkPos::toLong));
    private static void release(ServerLevel w){
        if(pin!=null)w.getChunkSource().removeRegionTicket(START_PIN,pin,2,pin);
        pin=null;
    }
    @SubscribeEvent public static void stage(ServerTickEvent.Post e){
        if(!ON||readyClose)return;
        var s=e.getServer();var l=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<210||
          l.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        if(Files.isRegularFile(STOP)){release(l);restore(l);readyClose=true;return;}
        if(pin!=null&&attempted&&s.getTickCount()>=releaseTick)release(l);
        try{
            if(p!=null&&cart!=null&&Files.isRegularFile(RECORD)&&!started&&cart.getControllingPassenger()==p){
                started=true;whip.use(l,p,InteractionHand.MAIN_HAND);
                LogUtils.getLogger().info("Intercity native wagon: player used stock whip to start first forward gear");
                return;
            }
            if(attempted||!Files.isRegularFile(STAGE)||!Files.isRegularFile(MANIFEST)||!Files.isRegularFile(WALK)||
              !Files.readString(WALK).startsWith("VERIFIED")||Files.exists(BUILT))return;
            var data=JsonParser.parseString(Files.readString(MANIFEST)).getAsJsonObject();
            if(!data.get("pavement_continuity_verified").getAsBoolean())return;
            var route=data.getAsJsonArray("route");
            var first=route.get(0).getAsJsonArray();var next=route.get(4).getAsJsonArray();
            int x=first.get(1).getAsInt(),z=first.get(2).getAsInt(),half=first.get(3).getAsInt();
            if(x<-4092||x>-4083||z<12465||z>12472||half<182||half>210)return;
            if(l.getChunkSource().getChunkNow(x>>4,z>>4)==null){
                if(pin==null){pin=new ChunkPos(x>>4,z>>4);l.getChunkSource().addRegionTicket(START_PIN,pin,2,pin);}
                return;
            }
            var player=s.getPlayerList().getPlayers().getFirst();
            if(player.isPassenger()||!player.isAlive()||player.serverLevel()!=l)return;
            attempted=true;releaseTick=s.getTickCount()+50;
            var id=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("trotting_wagons:conestoga_wagon"));
            whip=BuiltInRegistries.ITEM.get(ResourceLocation.parse("trotting_wagons:horse_whip"));
            if(whip==Items.AIR||!BuiltInRegistries.ENTITY_TYPE.getKey(id).getNamespace().equals("trotting_wagons"))
                throw new IllegalStateException("Native covered wagon or whip is not loaded");
            float heading=(float)Math.toDegrees(Math.atan2(x-next.get(1).getAsInt(),next.get(2).getAsInt()-z));
            double y=1+half/2.0;
            cart=id.create(l);
            if(cart==null)throw new IllegalStateException("No wagon entity");
            cart.moveTo(x+.5,y,z+.5,heading,0);
            if(!l.noCollision(cart,cart.getBoundingBox()))throw new IllegalStateException("Stage needs clearance");
            if(!l.getEntities((Entity)null,cart.getBoundingBox().inflate(10),q->q.getTags().contains("intercity_native_wagon")).isEmpty())
                throw new IllegalStateException("Existing staged wagon must be reviewed");
            p=player;old=p.position();oldYaw=p.getYRot();oldPitch=p.getXRot();formerMode=p.gameMode.getGameModeForPlayer();
            var ab=p.getAbilities();oldFly=ab.flying;oldMayFly=ab.mayfly;oldInvuln=ab.invulnerable;hand=p.getMainHandItem().copy();
            oldDay=l.getDayTime();oldTick=l.getGameTime();l.setDayTime(1000);
            oldDaylight=s.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);oldKeepInventory=s.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
            s.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,s);
            s.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true,s);
            oldHealth=p.getHealth();var food=p.getFoodData();oldFood=food.getFoodLevel();oldSaturation=food.getSaturationLevel();oldExhaustion=food.getExhaustionLevel();
            formerArmor=new ItemStack[4];var qa=new Item[]{Items.DIAMOND_HELMET,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_LEGGINGS,Items.DIAMOND_BOOTS};
            for(int i=0;i<4;i++){formerArmor[i]=p.getItemBySlot(ARMOR[i]).copy();p.setItemSlot(ARMOR[i],new ItemStack(qa[i]));}
            p.setHealth(p.getMaxHealth());food.setFoodLevel(20);food.setSaturation(20);food.setExhaustion(0);
            p.setGameMode(GameType.SURVIVAL);
            p.connection.teleport(x+.5,y,z+2.5,heading,8);
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            cart.getClass().getField("owner").set(cart,p.getUUID());
            cart.addTag("intercity_native_wagon");
            if(!l.addFreshEntity(cart))throw new IllegalStateException("Could not place native covered wagon");
            for(int side : new int[]{-1,1}){
                var horse=EntityType.HORSE.create(l);
                if(horse==null)throw new IllegalStateException("Could not stage horse");
                horse.moveTo(x+.5+side*1.25,y,z+4.5,heading,0);
                horse.setTamed(true);horse.setPersistenceRequired();
                if(!l.addFreshEntity(horse))throw new IllegalStateException("Native horse unavailable");
                horse.setLeashedTo(p,true);
                p.setShiftKeyDown(true);
                cart.interact(p,InteractionHand.MAIN_HAND);
                p.setShiftKeyDown(false);
            }
            var f=cart.getClass().getSuperclass().getSuperclass().getDeclaredField("horseUuids");
            f.setAccessible(true);
            var attached=(UUID[])f.get(cart);
            if(attached.length!=2||attached[0]==null||attached[1]==null)throw new IllegalStateException("Two live horses not attached");
            cart.interact(p,InteractionHand.MAIN_HAND);
            if(cart.getControllingPassenger()!=p)throw new IllegalStateException("Player did not take the actual driver seat");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(whip));
            Files.writeString(BUILT,"Two actual horses and player in driver seat; wagon "+cart.getUUID()+"\n",StandardOpenOption.CREATE_NEW);
        }catch(Exception ex){attempted=true;LogUtils.getLogger().error("Intercity wagon stage did not pass",ex);restore(l);}
    }
    private static void restore(ServerLevel l){
        if(p==null)return;
        // Cycle back to stationary via the mod itself, without writing vehicle speed.
        if(cart!=null&&cart.getControllingPassenger()==p&&whip!=null)try{
            var f=cart.getClass().getSuperclass().getSuperclass().getDeclaredField("speedLevel");f.setAccessible(true);
            for(int i=0;i<2&&f.getInt(cart)!=0;i++)whip.use(l,p,InteractionHand.MAIN_HAND);
        }catch(Exception ex){LogUtils.getLogger().warn("Could not verify parked wagon gear",ex);}
        if(p.isPassenger())p.stopRiding();
        p.setItemInHand(InteractionHand.MAIN_HAND,hand);p.setGameMode(formerMode);
        var ab=p.getAbilities();ab.flying=oldFly;ab.mayfly=oldMayFly;ab.invulnerable=oldInvuln;p.onUpdateAbilities();
        p.connection.teleport(old.x,old.y,old.z,oldYaw,oldPitch);
        l.setDayTime(oldDay+Math.max(0,l.getGameTime()-oldTick));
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
    public static final class Close {
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(ON&&readyClose)Minecraft.getInstance().stop();
        }
    }
}
