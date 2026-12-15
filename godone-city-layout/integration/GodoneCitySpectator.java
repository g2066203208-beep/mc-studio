package dev.aeroprobe;
import dev.realwalkers.city.CityStartupAdapter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The sole preview player is the actual camera, with temporary spectator mode; no world edits. */
@EventBusSubscriber(modid="aeroprobe")
public final class GodoneCitySpectator {
    private record Original(ServerPlayer player,ServerLevel level, Vec3 pos,float yaw,float pitch,GameType mode) {}
    private static Original original;
    static volatile boolean ready,complete;
    private static boolean used;
    private static int tick0;
    private static final String DIR=System.getProperty("godone.city.capture.dir");
    private record Look(Vec3 stand,Vec3 aim) {}
    static boolean foundationShot(){
        return DIR!=null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"foundation-shot.tsv"));
    }
    static boolean innerShot(){
        return DIR!=null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"inner-wall-shot.request"));
    }
    private static Look inner(ServerLevel level){
        try{
            var file=level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                 .resolve("data/godone-villager-inner-wall-v1.json");
            if(!java.nio.file.Files.isRegularFile(file))return null;
            var doc=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
            if(!"COMPLETE".equals(doc.get("status").getAsString()))return null;
            var p=doc.getAsJsonObject("plan");
            double x=p.get("x").getAsInt()+p.get("width").getAsInt()/2.0,z=p.get("z").getAsInt()+p.get("depth").getAsInt()/2.0;
            int y=0;
            for(var c:p.getAsJsonArray("rim"))y=Math.max(y,c.getAsJsonObject().get("y").getAsInt());
            return new Look(new Vec3(x,y+135,z+30),new Vec3(x,y,z));
        }catch(Exception ex){return null;}
    }
    private static Look foundation(ServerLevel level){
        try{
            var row=java.nio.file.Files.readString(java.nio.file.Path.of(DIR,"foundation-shot.tsv")).strip().split("\\s+");
            if(row.length!=3)return null;
            int x=Integer.parseInt(row[0]),y=Integer.parseInt(row[1]),z=Integer.parseInt(row[2]);
            if(Math.abs((long)x)>16_000_000||Math.abs((long)z)>16_000_000||y<level.getMinBuildHeight()||y+26>=level.getMaxBuildHeight())return null;
            return new Look(new Vec3(x+11.5,y+12,z+13.5),new Vec3(x+.5,y+1,z+.5));
        }catch(Exception ex){return null;}
    }
    private static Look closeGround(ServerLevel level,Vec3 origin){
        var edges=dev.realwalkers.city.CityBoundaryRenderer.activeEdges();
        Look best=null;double score=Double.MAX_VALUE;
        for(var e:edges){
            boolean xAxis=e.x2()!=e.x();
            int ox=xAxis?0:-e.uvSign(),oz=xAxis?e.uvSign():0;
            double dx=xAxis?1:0,dz=xAxis?0:1;
            double bx=(e.x()+e.x2())*.5,bz=(e.z()+e.z2())*.5;
            double x=bx+ox*4.5-dx*3.0,z=bz+oz*4.5-dz*3.0;
            var pos=net.minecraft.core.BlockPos.containing(x,0,z);
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null)continue;
            int y=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX()&15,pos.getZ()&15)+1;
            if(!level.getFluidState(pos.atY(y-1)).isEmpty())continue;
            var stand=new Vec3(x,y+.05,z);
            var aim=new Vec3(bx+dx*3,y+1.8,bz+dz*3);
            var hit=level.clip(new net.minecraft.world.level.ClipContext(stand.add(0,1.62,0),aim,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)continue;
            double s=stand.distanceToSqr(origin);
            if(s<score){score=s;best=new Look(stand,aim);}
        }
        return best;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        var server=e.getServer();
        if(DIR==null || java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"trade-visit.request")) || server.getPlayerCount()!=1 || !CityStartupAdapter.isCanonicalWorld(server))return;
        var player=server.getPlayerList().getPlayers().getFirst();
        if(original!=null) {
            if(complete || server.getTickCount()-tick0>1200) restore();
            return;
        }
        if(used || !player.isAlive() || player.serverLevel()!=server.overworld())return;
        var shot=innerShot()?inner(player.serverLevel()):foundationShot()?foundation(player.serverLevel()):closeGround(player.serverLevel(),player.position());
        if(shot==null)return;
        used=true;
        tick0=server.getTickCount();
        original=new Original(player,player.serverLevel(),player.position(),player.getYRot(),player.getXRot(),player.gameMode.getGameModeForPlayer());
        // Geometry and ground height are derived from the saved layout and already loaded terrain.
        player.setGameMode(GameType.SPECTATOR);
        Vec3 location=shot.stand();
        Vec3 delta=shot.aim().subtract(location).subtract(0,1.62,0);
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z)));
        player.teleportTo(player.serverLevel(),location.x,location.y,location.z,yaw,pitch);
        player.lookAt(EntityAnchorArgument.Anchor.EYES,shot.aim());
        ready=true;
        System.out.println("GODONE_CITY_CAPTURE SPECTATOR_READY focus="+(innerShot()?"inner-wall-overview":foundationShot()?"foundation":"boundary")+" actual_world=true");
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) { if(original!=null)restore(); }
    private static void restore() {
        ready=false;
        var state=original;
        original=null;
        state.player.teleportTo(state.level,state.pos.x,state.pos.y,state.pos.z,state.yaw,state.pitch);
        state.player.setGameMode(state.mode);
        System.out.println("GODONE_CITY_CAPTURE SPECTATOR_RESTORED");
    }
}
