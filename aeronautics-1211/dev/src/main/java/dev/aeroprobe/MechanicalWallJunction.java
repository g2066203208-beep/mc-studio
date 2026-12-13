package dev.aeroprobe;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.mojang.logging.LogUtils;

@EventBusSubscriber(modid="aeroprobe")
public final class MechanicalWallJunction {
    private static final Path ARM=Path.of(".mechanical-wall-junction"), OUT=Path.of("evidence/mechanical-wall-junction-proof.txt"),
       VIEW=Path.of(".mechanical-wall-junction-view");
    private static int phase;
    private static volatile boolean recordingReady;
    private static ServerPlayer p;
    private static Vec3 old;
    private static boolean flying,mayfly,undamageable;
    private static float yaw,pitch;
    private static long originalDay,originalGame;
    private record Edit(BlockPos pos,BlockState before,BlockState after) {}
    private static BlockState mat(String s){
       var b=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdeco",s));
       if(b==Blocks.AIR)throw new IllegalStateException("missing Deco "+s);
       return b.defaultBlockState();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
      if(phase>=2||!Boolean.getBoolean("realwalkers.mechanicalWallJunction")||!Files.isRegularFile(ARM))return;
      var s=ev.getServer();var w=s.overworld();
      if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
      var edits=new ArrayList<Edit>();int applied=0;
      try{
       if(phase==0){
        if(!Files.readString(Path.of("evidence/mechanical-full-wall-proof.txt")).startsWith("VERIFIED"))throw new IllegalStateException("ring not verified");
        var brick=mat("dusk_bricks");var trim=mat("scarlet_bricks");var metal=mat("industrial_iron_sheet_metal");
        for(int x=-8684;x<=-8683;x++)for(int z=12613;z<=12615;z++){
            var c=w.getChunk(x>>4,z>>4);int ground=c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
            if(ground<108||ground>124)throw new IllegalStateException("unexpected junction height "+ground);
            for(int y=ground;y<=132;y++){
                var q=new BlockPos(x,y,z);var a=c.getBlockState(q);
                var want=(y==132||y==129)?metal:y==128?trim:brick;
                if(a.getBlock()==want.getBlock())continue;
                var id=BuiltInRegistries.BLOCK.getKey(a.getBlock());
                if(!a.isAir()&&(!id.getNamespace().equals("minecraft")||a.hasBlockEntity()||!a.getFluidState().isEmpty()||
                 !Set.of("grass_block","dirt","stone","andesite","short_grass","tall_grass","vine","oak_leaves").contains(id.getPath())))
                    throw new IllegalStateException("protecting "+id+" "+q);
                if(!w.getEntitiesOfClass(LivingEntity.class,new AABB(q)).isEmpty())return;
                edits.add(new Edit(q,a,want));
            }
        }
        for(var q:edits){
            if(w.getBlockState(q.pos)!=q.before||!w.setBlock(q.pos,q.after,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))throw new IllegalStateException("stale junction "+q.pos);
            applied++;
        }
        for(var q:edits)if(w.getBlockState(q.pos).getBlock()!=q.after.getBlock())throw new IllegalStateException("junction readback "+q.pos);
        Files.writeString(OUT,"VERIFIED gate corner junction: closed two centerline positions and six support columns; "+applied+" Deco blocks.\n",StandardOpenOption.CREATE_NEW);
        s.saveEverything(true,true,true);
        LogUtils.getLogger().info("MECH_JUNCTION SAVED {} Deco blocks",applied);
        phase=1;
       }
       if(phase==1){
        p=s.getPlayerList().getPlayers().getFirst();if(p.isPassenger())p.stopRiding();
        old=p.position();yaw=p.getYRot();pitch=p.getXRot();
        var a=p.getAbilities();flying=a.flying;mayfly=a.mayfly;undamageable=a.invulnerable;a.flying=a.mayfly=a.invulnerable=true;p.onUpdateAbilities();
        originalDay=w.getDayTime();originalGame=w.getGameTime();w.setDayTime(5000);
        p.connection.teleport(-8830.5,449,12486.5,0,90);
        recordingReady=true;phase=2;
       }
      }catch(Exception ex){
          if(phase==0)for(int i=applied-1;i>=0;i--){var q=edits.get(i);if(w.getBlockState(q.pos).getBlock()==q.after.getBlock())w.setBlock(q.pos,q.before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
          phase=2;LogUtils.getLogger().error("MECH_JUNCTION STOPPED",ex);
          try{Files.writeString(OUT,"STOPPED "+ex+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception ignored){}
      }
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Check {
      static int frames;
      @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post ev){
        if(!recordingReady||Files.exists(VIEW))return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        boolean clear=mc.screen==null&&mc.player!=null&&Math.abs(mc.player.getX()+8830.5)<2&&mc.levelRenderer.countRenderedSections()>=100;
        frames=clear?frames+1:0;
        if(frames>=120)try{Files.writeString(VIEW,"full ring top-down, game ready\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
      }
    }
    @SubscribeEvent public static void exit(net.neoforged.neoforge.event.server.ServerStoppingEvent ev){
      if(p==null||old==null)return;
      p.connection.teleport(old.x,old.y,old.z,yaw,pitch);
      var a=p.getAbilities();a.flying=flying;a.mayfly=mayfly;a.invulnerable=undamageable;p.onUpdateAbilities();
      var w=ev.getServer().overworld();w.setDayTime(originalDay+Math.max(0,w.getGameTime()-originalGame));
    }
}
