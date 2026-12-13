package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="aeroprobe")
public final class QichengCartDriveQa {
    private static final Path ARM=Path.of(".jj-qicheng-cart.ready"),OUT=Path.of("qicheng-cart-proof-r3.txt");
    private static final BlockPos PAD=new BlockPos(-4050,94,12309);
    private static final ResourceLocation CART=ResourceLocation.parse("reinsandroads:wooden_cart");
    private static int stage, wait, attempts;
    private static Horse horse;
    private static Entity cart;
    private static Vec3 start,prev;
    private static double max,travel;
    private static int samples;
    private static ServerPlayer actor;
    private static ItemStack held;
    private static long originalDay,firstGameTime;
    private static boolean originalInvulnerable,originalRain,originalThunder;
    private static int originalClear,originalRainTime;
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev) {
        if(stage>=8||!Boolean.getBoolean("realwalkers.qichengCartDriveQa")||!Files.isRegularFile(ARM))return;
        var s=ev.getServer();var w=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||
           !"Qicheng".equals(s.getWorldData().getLevelName())||w.getSeed()!=162601)return;
        var p=s.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=w||p.isSpectator()||!p.isAlive()||s.getTickCount()<wait)return;
        var hand=InteractionHand.MAIN_HAND;
        try {
            if(stage==0){
                if(p.isPassenger()||!p.onGround())return;
                actor=p;held=p.getItemInHand(hand).copy();
                originalDay=w.getDayTime();firstGameTime=w.getGameTime();
                var climate=s.getWorldData().overworldData();
                originalClear=climate.getClearWeatherTime();originalRainTime=climate.getRainTime();
                originalRain=climate.isRaining();originalThunder=climate.isThundering();
                originalInvulnerable=p.getAbilities().invulnerable;p.getAbilities().invulnerable=true;p.onUpdateAbilities();
                w.setWeatherParameters(1600,0,false,false);
                w.setDayTime(3700);
                p.connection.teleport(-4050.5,95,12307.5,0,12);
                wait=s.getTickCount()+100;stage=1;return;
            }
            if(stage==1){
                for(int i=-5;i<=5;i++)for(int j=-5;j<=27;j++) {
                    var q=PAD.offset(i,0,j);
                    if(!w.getBlockState(q).is(Blocks.POLISHED_TUFF)&&!w.getBlockState(q).is(Blocks.TUFF_BRICKS))
                        throw new IllegalStateException("test range not flat Qicheng stone at "+q);
                    if(!w.getBlockState(q.above()).getCollisionShape(w,q.above()).isEmpty())
                        throw new IllegalStateException("test range blocked "+q);
                }
                var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse("reinsandroads:spruce_merchant_wagon"));
                if(item==Items.AIR)throw new IllegalStateException("wagon item did not register");
                var carts=w.getEntities((Entity)null,new AABB(PAD).inflate(5),
                    q->BuiltInRegistries.ENTITY_TYPE.getKey(q.getType()).equals(CART));
                if(carts.size()==1&&Math.abs(carts.getFirst().getZ()-12309.5)<.1){
                    cart=carts.getFirst();
                    var owned=w.getEntitiesOfClass(Horse.class,new AABB(PAD).inflate(7),
                        h->p.getUUID().equals(h.getOwnerUUID())&&!h.isBaby()&&!h.isPassenger()&&!h.isVehicle());
                    var already=cart.getClass().getMethod("horse").invoke(cart);
                    if(already instanceof Horse hitched&&p.getUUID().equals(hitched.getOwnerUUID()))horse=hitched;
                    else{
                        if(owned.size()!=1)throw new IllegalStateException("ambiguous test horse set");
                        horse=owned.getFirst();
                    }
                }else{
                    if(!carts.isEmpty())throw new IllegalStateException("ambiguous wagon site");
                    p.setItemInHand(hand,new ItemStack(item));
                    var hit=new BlockHitResult(new Vec3(-4049.5,95,12309.5),Direction.UP,PAD,false);
                    var result=item.useOn(new UseOnContext(p,hand,hit));
                    carts=w.getEntities((Entity)null,new AABB(PAD).inflate(5),
                        q->BuiltInRegistries.ENTITY_TYPE.getKey(q.getType()).equals(CART));
                    if(!result.consumesAction()||carts.size()!=1)throw new IllegalStateException("official wagon placement "+result);
                    cart=carts.getFirst();
                    horse=EntityType.HORSE.create(w);
                    if(horse==null)throw new IllegalStateException("horse creation");
                    horse.moveTo(cart.getX(),cart.getY(),cart.getZ()+3.0,0,0);
                    horse.tameWithName(p);
                    if(!w.addFreshEntity(horse))throw new IllegalStateException("horse spawn");
                }
                var spec=cart.getClass().getMethod("kind").invoke(cart);
                double front=((Number)spec.getClass().getMethod("horseZ").invoke(spec)).doubleValue();
                if(cart.getClass().getMethod("horse").invoke(cart)!=horse){
                    horse.moveTo(cart.getX(),cart.getY(),cart.getZ()+front,0,0);
                    if(!horse.isLeashed())horse.setLeashedTo(p,true);
                }
                p.setItemInHand(hand,new ItemStack(Items.LEAD));
                LogUtils.getLogger().info("QICHENG_CART ORIGINAL_PLACEMENT merchant cart, adult vanilla horse");
                wait=s.getTickCount()+12;stage=2;return;
            }
            if(stage==2){
                if(cart.getClass().getMethod("horse").invoke(cart)!=horse)
                    cart.interactAt(p,new Vec3(0,0.8,1.35),hand);
                var actual=cart.getClass().getMethod("horse").invoke(cart);
                if(actual!=horse){
                    if(++attempts>5)throw new IllegalStateException("ordinary lead interaction did not hitch");
                    var spec=cart.getClass().getMethod("kind").invoke(cart);
                    double front=((Number)spec.getClass().getMethod("horseZ").invoke(spec)).doubleValue();
                    horse.moveTo(cart.getX()+((attempts%3)-1)*.4,cart.getY(),cart.getZ()+front,0,0);
                    if(!horse.isLeashed())horse.setLeashedTo(p,true);
                    wait=s.getTickCount()+10;return;
                }
                p.setItemInHand(hand,ItemStack.EMPTY);
                p.setShiftKeyDown(true);
                cart.interact(p,hand);
                p.setShiftKeyDown(false);
                if(p.containerMenu==p.inventoryMenu)throw new IllegalStateException("normal cargo interaction did not open");
                p.containerMenu.getSlot(0).set(new ItemStack(Items.WHEAT,16));
                p.containerMenu.broadcastChanges();
                LogUtils.getLogger().info("QICHENG_CART HITCHED and native cargo menu open: 16 wheat");
                wait=s.getTickCount()+75;stage=3;return;
            }
            if(stage==3){
                p.closeContainer();
                // The release has ray-selected seats: stand beside the driver and look at its seat.
                p.connection.teleport(cart.getX()-3.0,cart.getY(),cart.getZ()+1.26,-90,13);
                wait=s.getTickCount()+15;stage=5;return;
            }
            if(stage==5){
                cart.interactAt(p,new Vec3(-.45,1.02,1.26),hand);
                if(cart.getControllingPassenger()!=p)throw new IllegalStateException("ordinary cab boarding did not grant steering");
                start=prev=cart.position();stage=4;
                LogUtils.getLogger().info("QICHENG_CART INPUT_READY genuine driver; no position writes from here");return;
            }
            if(stage==4){
                if(cart.getControllingPassenger()!=p)throw new IllegalStateException("driver left");
                Vec3 now=cart.position();
                travel+=prev.distanceTo(now);max=Math.max(max,now.distanceTo(start));prev=now;samples++;
                if(cart.getClass().getMethod("horse").invoke(cart)!=horse)throw new IllegalStateException("real horse detached");
                if(max>=12&&samples>=90){
                    restore(p,w);stage=8;
                    String proof=String.format(java.util.Locale.ROOT,
                        "VERIFIED official wagon + vanilla horse, native lead/cargo/driver; displacement=%.2f travel=%.2f samples=%d%n",max,travel,samples);
                    Files.writeString(OUT,proof);LogUtils.getLogger().info("QICHENG_CART {}",proof);
                }else if(samples>900)throw new IllegalStateException("not enough native movement: "+max);
            }
        }catch(Exception e){
            if(actor!=null&&held!=null)restore(p,w);
            stage=8;
            try{Files.writeString(OUT,"REFUSED "+e+"\n");}catch(Exception ignored){}
            LogUtils.getLogger().error("QICHENG_CART halt",e);
        }
    }
    private static void restore(ServerPlayer p,ServerLevel w){
        p.setItemInHand(InteractionHand.MAIN_HAND,held);
        p.getAbilities().invulnerable=originalInvulnerable;p.onUpdateAbilities();
        w.setDayTime(originalDay+Math.max(0,w.getGameTime()-firstGameTime));
        w.setWeatherParameters(originalClear,originalRainTime,originalRain,originalThunder);
    }
    @SubscribeEvent public static void stopping(net.neoforged.neoforge.event.server.ServerStoppingEvent ev){
        if(actor!=null&&held!=null&&stage<8){restore(actor,ev.getServer().overworld());stage=8;}
    }
}
