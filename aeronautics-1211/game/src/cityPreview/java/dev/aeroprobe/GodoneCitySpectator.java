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
    static boolean outerShot(){
        return DIR!=null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"outer-wall-shot.request"));
    }
    static boolean candidateShot(){
        return DIR!=null && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"candidate-city-shot.request"));
    }
    private static Look candidate(ServerLevel level){
        try{
            var file=java.nio.file.Path.of(DIR,"commercial-endpoints.json");
            var doc=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
            if(doc.get("seed").getAsLong()!=level.getSeed())return null;
            var p=doc.getAsJsonObject("territories").getAsJsonObject("second");
            int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE,high=Integer.MIN_VALUE;
            var cells=new java.util.HashMap<dev.realwalkers.city.CityPlanner.Point,Integer>();
            for(var row:p.getAsJsonArray("cells")){
                var r=row.getAsJsonObject();var q=r.getAsJsonObject("point");int x=q.get("x").getAsInt(),z=q.get("z").getAsInt(),y=r.get("elevation").getAsInt();
                minX=Math.min(x,minX);maxX=Math.max(x,maxX);minZ=Math.min(z,minZ);maxZ=Math.max(z,maxZ);high=Math.max(high,y);
                cells.put(new dev.realwalkers.city.CityPlanner.Point(x,z),y);
            }
            if(cells.size()<500||cells.size()>600)return null;
            var lines=new java.util.ArrayList<CandidateCityOverlay.Line>();
            for(var row:p.getAsJsonArray("enclosure")){
                var r=row.getAsJsonObject();var point=r.getAsJsonObject("point");
                int x=point.get("x").getAsInt(),z=point.get("z").getAsInt(),a=x*16,b=z*16;
                double y=cells.get(new dev.realwalkers.city.CityPlanner.Point(x,z))+5;
                switch(r.get("side").getAsString()){
                    case "NORTH"->lines.add(new CandidateCityOverlay.Line(a,b,a+16,b,y));
                    case "SOUTH"->lines.add(new CandidateCityOverlay.Line(a,b+16,a+16,b+16,y));
                    case "EAST"->lines.add(new CandidateCityOverlay.Line(a+16,b,a+16,b+16,y));
                    case "WEST"->lines.add(new CandidateCityOverlay.Line(a,b,a,b+16,y));
                }
            }
            CandidateCityOverlay.candidateLines=java.util.List.copyOf(lines);
            CandidateCityOverlay.requiredChunks=java.util.Set.copyOf(cells.keySet());
            double x=(minX+maxX+1)*8.0,z=(minZ+maxZ+1)*8.0,span=Math.max(maxX-minX+1,maxZ-minZ+1)*16.0;
            return new Look(new Vec3(x,high+span*.78,z+span*.025),new Vec3(x,high-10,z));
        }catch(Exception ex){System.err.println("GODONE_CANDIDATE_READ "+ex);return null;}
    }
    private static Look outer(ServerLevel level){
        try{
            var file=level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("data/godone-villager-exterior-wall-regular-v1.json");
            if(!java.nio.file.Files.isRegularFile(file))return null;
            var doc=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
            if(!"COMPLETE".equals(doc.get("status").getAsString()))return null;
            int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE,ground=Integer.MIN_VALUE;
            for(var row:doc.getAsJsonObject("plan").getAsJsonArray("rim")){
                var r=row.getAsJsonObject();int x=r.get("x").getAsInt(),z=r.get("z").getAsInt(),y=r.get("y").getAsInt();
                minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);ground=Math.max(ground,y);
            }
            double x=(maxX+minX)/2.,z=(maxZ+minZ)/2.;
            double height=Math.max(maxX-minX,maxZ-minZ)*.82;
            return new Look(new Vec3(x,ground+height,z+height*.15),new Vec3(x,ground-20,z));
        }catch(Exception ex){return null;}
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
        if(DIR==null || (java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"trade-visit.request")) || java.nio.file.Files.isRegularFile(java.nio.file.Path.of(DIR,"build-intercity-road.request"))) || server.getPlayerCount()!=1 || !CityStartupAdapter.isCanonicalWorld(server))return;
        var player=server.getPlayerList().getPlayers().getFirst();
        if(original!=null) {
            if(candidateShot()&&!complete)CandidateTerrainReadiness.advance(server,original.level);
            if(complete || server.getTickCount()-tick0>(candidateShot()?12000:outerShot()?2800:1200)) {
                CandidateTerrainReadiness.release(original.level);restore();
            }
            return;
        }
        if(used || !player.isAlive() || player.serverLevel()!=server.overworld())return;
        var shot=candidateShot()?candidate(player.serverLevel()):outerShot()?outer(player.serverLevel()):innerShot()?inner(player.serverLevel()):foundationShot()?foundation(player.serverLevel()):closeGround(player.serverLevel(),player.position());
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
        System.out.println("GODONE_CITY_CAPTURE SPECTATOR_READY focus="+(candidateShot()?"mechanical-candidate-overview":outerShot()?"outer-wall-overview":innerShot()?"inner-wall-overview":foundationShot()?"foundation":"boundary")+" actual_world=true");
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) { if(original!=null){CandidateTerrainReadiness.release(original.level);restore();} }
    private static void restore() {
        ready=false;
        var state=original;
        original=null;
        state.player.teleportTo(state.level,state.pos.x,state.pos.y,state.pos.z,state.yaw,state.pitch);
        state.player.setGameMode(state.mode);
        System.out.println("GODONE_CITY_CAPTURE SPECTATOR_RESTORED");
    }
}
