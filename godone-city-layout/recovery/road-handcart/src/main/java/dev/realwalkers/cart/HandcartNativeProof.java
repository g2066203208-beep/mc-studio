package dev.realwalkers.cart;

import java.nio.file.*;
import java.util.UUID;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Exact one-shot fixture: ordinary Villager AI moves, and the same handcart uses its regular actor-facing contact API. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class HandcartNativeProof {
    private static final String DIR=System.getProperty("godone.handcartProof","");
    private static int readyTicks,t,phase,close;
    private static volatile int capture;
    private static volatile boolean ready,done;
    private static GodoneHandcart cart;
    private static Villager mover;
    private static ServerPlayer viewer;
    private static Vec3 location,viewBefore;
    private static float oldYaw,oldPitch;
    private static boolean camera,obstaclePlaced;
    private static BlockPos obstacle;
    private static double start,pull,push;
    private static UUID id;
    private static boolean requested(){return HandcartRegistry.ENABLED&&DIR.matches("/tmp/[A-Za-z0-9._-]+")
        &&Files.isRegularFile(Path.of(DIR,"run-handcart.request"));}
    @SubscribeEvent public static void client(ClientTickEvent.Post e){
        if(!requested())return;var mc=Minecraft.getInstance();
        if(mc.getSingleplayerServer()==null||mc.player==null||mc.screen!=null)return;
        ready=++readyTicks>=100;
        if(done&&++close>=70)mc.stop();
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post e){
        int now=capture;if(now==0)return;capture=0;
        try(var png=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())){
            png.writeToFile(Path.of(DIR,now==1?"01-pull.png":"02-push.png"));
        }catch(Exception ex){LogUtils.getLogger().warn("GODONE_HANDCART_CAPTURE_FAILED",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent ignored){
        if(requested()&&!done&&viewer!=null)cleanup();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        try{step(event);}catch(RuntimeException ex){
            LogUtils.getLogger().warn("GODONE_HANDCART_PROOF_EXCEPTION",ex);
            fail("exercise stopped, temporary fixtures recovered");
        }
    }
    private static void step(ServerTickEvent.Post event){
        if(!ready||done||!requested())return;
        var s=event.getServer();if(s.isDedicatedServer()||s.getPlayerCount()!=1||!(s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource))return;
        if(viewer==null){
            viewer=s.getPlayerList().getPlayers().getFirst();
            if(!viewer.isCreative()||viewer.serverLevel()!=s.overworld()){done=true;return;}
            var l=viewer.serverLevel();var g=find(l,viewer);
            if(g==null){fail("no already-loaded unoccupied grass bay");return;}
            viewBefore=viewer.position();oldYaw=viewer.getYRot();oldPitch=viewer.getXRot();
            location=Vec3.atBottomCenterOf(g.above());obstacle=g.offset(0,1,7);
            cart=(GodoneHandcart)HandcartRegistry.type().create(l);mover=EntityType.VILLAGER.create(l);
            if(cart==null||mover==null){fail("no registered entity");return;}
            id=cart.getUUID();cart.addTag("godone-handcart-proof-own");mover.addTag("godone-handcart-proof-own");
            cart.moveTo(location.x,location.y,location.z,0,0);
            mover.moveTo(location.x,location.y,location.z+1.36,0,0);mover.setPersistenceRequired();mover.setInvulnerable(true);
            cart.proofCargo().setItem(0,new ItemStack(Items.WHEAT,13));
            if(!l.addFreshEntity(cart)||!l.addFreshEntity(mover)){fail("failed to stage temporary entities");return;}
            LogUtils.getLogger().info("GODONE_HANDCART_TEST_BAY {}",g);
            return;
        }
        if(cart==null||mover==null||!cart.isAlive()||!mover.isAlive()){fail("fixture stopped");return;}
        var l=viewer.serverLevel();
        t++;
        if(phase==0){
            if(t==15){
                if(!cart.grabHandle(mover,HandcartGeometry.Mode.PULL)){fail("front handle rejected");return;}
                start=cart.getZ();
                // Camera only is relocated; the two measured moves below use real navigation and entity collision.
                viewer.teleportTo(l,location.x+5.8,location.y+2.5,location.z+2,94,18);
                camera=true;
            }
            if(t>=16){
                mover.setYRot(0);mover.setYHeadRot(0);
                if(t%7==0)mover.getNavigation().moveTo(location.x,location.y,location.z+3.9,.75);
                if(cart.getZ()-start>.85&&t>32)captureOnce(1);
            }
            if(t>=85){
                pull=cart.getZ()-start;
                cart.releaseHandle(mover);
                if(pull<.7){fail("insufficient pulled distance "+pull);return;}
                mover.getNavigation().stop();
                mover.moveTo(cart.getX(),cart.getY(),cart.getZ()-1.36,0,0);mover.setYRot(0);mover.setYHeadRot(0);
                t=0;phase=1;
            }
        }else if(phase==1){
            if(t==4){
                if(!cart.grabHandle(mover,HandcartGeometry.Mode.PUSH)){fail("rear handle rejected");return;}
                start=cart.getZ();
            }
            if(t>4){
                mover.setYRot(0);mover.setYHeadRot(0);
                if(t%7==0)mover.getNavigation().moveTo(location.x,location.y,location.z+3.2,.85);
                if(cart.getZ()-start>.55&&t>20)captureOnce(2);
            }
            if(t>=70){
                push=cart.getZ()-start;
                if(push<.5){fail("insufficient pushed distance "+push);return;}
                if(!l.getBlockState(obstacle).isAir()){fail("collision cell changed");return;}
                obstaclePlaced=l.setBlock(obstacle,Blocks.HAY_BLOCK.defaultBlockState(),3);
                if(!obstaclePlaced){fail("could not place isolated proof obstacle");return;}
                t=0;phase=2;
            }
        }else{
            mover.setYRot(0);mover.setYHeadRot(0);
            if(t%7==0)mover.getNavigation().moveTo(location.x,location.y,location.z+6.55,.85);
            if(t>=40){
                double z=cart.getBoundingBox().maxZ;
                boolean collision=cart.wasCollisionLimited()&&z<=obstacle.getZ()+.001;
                boolean same=id.equals(cart.getUUID())&&cart.cargoAmount()==13;
                LogUtils.getLogger().info("GODONE_HANDCART_NATIVE_RESULT pull_blocks={} push_blocks={} actual_collision={} same_uuid_and_13_cargo={}",pull,push,collision,same);
                cleanup();done=true;
            }
        }
    }
    private static int capturedFlags;
    private static void captureOnce(int n){if((capturedFlags&(1<<n))==0){capturedFlags|=1<<n;capture=n;}}
    private static void fail(String reason){LogUtils.getLogger().warn("GODONE_HANDCART_PROOF_FAIL {}",reason);cleanup();done=true;}
    private static void cleanup(){
        if(cart!=null&&cart.getTags().contains("godone-handcart-proof-own"))cart.discard();
        if(mover!=null&&mover.getTags().contains("godone-handcart-proof-own"))mover.discard();
        if(viewer!=null){
            var l=viewer.serverLevel();
            if(obstaclePlaced&&l.getBlockState(obstacle).is(Blocks.HAY_BLOCK))l.removeBlock(obstacle,false);
            if(camera)viewer.teleportTo(l,viewBefore.x,viewBefore.y,viewBefore.z,oldYaw,oldPitch);
        }
        LogUtils.getLogger().info("GODONE_HANDCART_TEMP_CLEANUP");
    }
    private static BlockPos find(ServerLevel l,ServerPlayer user){
        var p=user.blockPosition();
        for(int[] v:new int[][]{{38,0},{39,13},{38,-13},{-42,0},{-40,-12},{-40,13}}){
            var g=p.offset(v[0],-1,v[1]);boolean valid=true;
            for(int x=-3;x<=3&&valid;x++)for(int z=-3;z<=9&&valid;z++){
                var cell=g.offset(x,0,z);
                var chunk=l.getChunkSource().getChunkNow(cell.getX()>>4,cell.getZ()>>4);
                if(chunk==null||!chunk.getBlockState(cell).is(Blocks.GRASS_BLOCK)
                 ||chunk.getAllStarts().values().stream().anyMatch(n->n.isValid())
                 ||chunk.getAllReferences().values().stream().anyMatch(n->!n.isEmpty())){valid=false;break;}
                for(int y=1;y<=4;y++)if(!chunk.getBlockState(cell.above(y)).isAir()){valid=false;break;}
            }
            if(valid&&l.getEntities((net.minecraft.world.entity.Entity)null,new AABB(g.getX()-3,g.getY()+1,g.getZ()-3,g.getX()+4,g.getY()+5,g.getZ()+10)).isEmpty())return g;
        }return null;
    }
}
