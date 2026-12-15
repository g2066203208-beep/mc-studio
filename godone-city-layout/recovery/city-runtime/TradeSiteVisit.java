package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in site QA: temporarily visits the chosen native candidate, measures loaded terrain and returns. */
final class TradeSiteVisit {
    record Position(ServerPlayer player,ServerLevel level,Vec3 pos,float yaw,float pitch,GameType mode) {}
    record Point(int x,int z,int y,String terrain) {}
    private final List<Point> readings=new ArrayList<>();
    private int phase,started,index,tx,tz,probeIndex;
    private Position origin;
    private Path out;
    private Path buildResult;
    private boolean build;
    static void register(){
        var q=new TradeSiteVisit();
        NeoForge.EVENT_BUS.addListener(q::tick);
        NeoForge.EVENT_BUS.addListener(q::stop);
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(phase==2||!CityStartupAdapter.isCanonicalWorld(s)||s.getPlayerCount()!=1)return;
        try {
            if(phase==0){
                String dir=System.getProperty("godone.city.capture.dir","");
                if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
                var request=Path.of(dir,"trade-visit.request");
                if(!Files.isRegularFile(request,LinkOption.NOFOLLOW_LINKS)||Files.size(request)>1024)return;
                var row=Files.readString(request).strip().split("\\s+");
                if(row.length!=2||!row[0].matches("/tmp/[A-Za-z0-9._-]+/trade-scout.json"))throw new IllegalArgumentException("Invalid scout reference");
                var scout=JsonParser.parseString(Files.readString(Path.of(row[0]))).getAsJsonObject();
                if(!"NATIVE_NOISE_RECON_ONLY".equals(scout.get("phase").getAsString()))throw new IllegalArgumentException("Invalid scout phase");
                var pick=scout.getAsJsonArray("sites").get(Integer.parseInt(row[1])).getAsJsonObject();
                var p=s.getPlayerList().getPlayers().getFirst();
                if(p.serverLevel()!=s.overworld()||!p.isAlive()||p.isPassenger())return;
                tx=pick.get("x").getAsInt();tz=pick.get("z").getAsInt();
                if(Math.abs((long)tx)>1_000_000||Math.abs((long)tz)>1_000_000)throw new IllegalArgumentException("Outside QA bounds");
                out=Path.of(dir,"trade-visit.json");
                buildResult=Path.of(dir,"trade-foundation.json");
                build=Files.isRegularFile(Path.of(dir,"trade-build.approved"),LinkOption.NOFOLLOW_LINKS)
                    && !Files.exists(buildResult);
                if(Files.exists(out)){phase=2;return;}
                origin=new Position(p,p.serverLevel(),p.position(),p.getYRot(),p.getXRot(),p.gameMode.getGameModeForPlayer());
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(origin.level,tx*16+8.5,pick.get("maxY").getAsInt()+26,tz*16+8.5,0,45);
                phase=1;started=s.getTickCount();
                LogUtils.getLogger().info("GODONE_TRADE_VISIT_START surveyed_only=true");
                return;
            }
            if(s.getTickCount()-started>1200){
                LogUtils.getLogger().info("GODONE_TRADE_VISIT_DEFERRED scanned={}",index);finish();return;
            }
            if(s.getCurrentSmoothedTickTime()>48)return;
            var level=origin.level;
            for(int n=0;n<8&&index<81;n++,probeIndex++){
                int marker=probeIndex%81;
                int cx=tx+marker%9-4,cz=tz+marker/9-4;
                // Retry unloaded chunks in subsequent sweeps without tickets, avoiding partial certificates.
                var c=level.getChunkSource().getChunkNow(cx,cz);
                if(c==null||seen[marker])continue;
                seen[marker]=true;index++;
                for(int z=2;z<16;z+=4)for(int x=2;x<16;x+=4){
                    int y=c.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
                    var p=new BlockPos(cx*16+x,y,cz*16+z);var b=c.getBlockState(p);
                    boolean wet=c.getFluidState(p).is(FluidTags.WATER)||b.is(Blocks.ICE)||b.is(Blocks.PACKED_ICE);
                    boolean wood=b.is(BlockTags.LOGS)||b.is(BlockTags.LEAVES);
                    boolean soil=b.is(BlockTags.DIRT)||b.is(BlockTags.SAND)||b.is(BlockTags.BASE_STONE_OVERWORLD)
                        ||b.is(Blocks.GRAVEL)||b.is(Blocks.SNOW)||b.is(Blocks.SNOW_BLOCK);
                    readings.add(new Point(p.getX(),p.getZ(),y,wet?"water":wood?"wood":soil?"natural":"other"));
                }
            }
            if(index<81)return;
            var stats=new TreeMap<String,Integer>();
            for(var r:readings)stats.merge(r.terrain(),1,Integer::sum);
            CityStartupAdapter.publish(out,new Gson().toJson(Map.of("phase","VISITED_REAL_TERRAIN_ONLY","chunks",index,
                "stats",stats,"columns",readings)));
            LogUtils.getLogger().info("GODONE_TRADE_VISIT_OK chunks={} samples={} surface_only=true stats={}",index,readings.size(),stats);
            if(build) firstFoundation(level);
            finish();
        } catch(Exception ex){LogUtils.getLogger().warn("Trade candidate visit stopped",ex);finish();}
    }
    private record Change(BlockPos floor,boolean trim) {}
    /** First construction phase: an eleven-block stone square on a wholly verified natural pad. */
    private void firstFoundation(ServerLevel level) throws java.io.IOException {
        var centers=new ArrayList<Point>();
        readings.stream().filter(v->v.terrain().equals("natural")).forEach(centers::add);
        centers.sort(Comparator.comparingLong(v->Math.abs((long)v.x()-tx*16-8)+Math.abs((long)v.z()-tz*16-8)));
        for(var center:centers){
            var work=new ArrayList<Change>();
            boolean safe=true;
            for(int dx=-5;dx<=5&&safe;dx++)for(int dz=-5;dz<=5;dz++){
                int bx=center.x()+dx,bz=center.z()+dz;
                var chunk=level.getChunkSource().getChunkNow(bx>>4,bz>>4);
                if(chunk==null || chunk.getAllStarts().values().stream().anyMatch(start->start.isValid())){safe=false;break;}
                int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx&15,bz&15);
                var pos=new BlockPos(bx,y,bz);
                var base=chunk.getBlockState(pos);
                var cover=chunk.getBlockState(pos.above());
                boolean nativeFloor=base.is(Blocks.GRASS_BLOCK)||base.is(Blocks.DIRT)||base.is(Blocks.STONE)
                    ||base.is(Blocks.COARSE_DIRT)||base.is(Blocks.GRAVEL)||base.is(Blocks.SAND)
                    ||base.is(Blocks.RED_SAND)||base.is(Blocks.SANDSTONE)||base.is(Blocks.RED_SANDSTONE);
                boolean smallCover=cover.isAir()||cover.is(Blocks.SHORT_GRASS)||cover.is(Blocks.FERN);
                if(!nativeFloor||!smallCover||Math.abs(y-center.y())>1||!chunk.getFluidState(pos).isEmpty()
                   ||!chunk.getBlockState(pos.above(2)).isAir()||!chunk.getBlockState(pos.above(3)).isAir()){
                    safe=false;break;
                }
                work.add(new Change(pos,Math.abs(dx)==5||Math.abs(dz)==5));
            }
            if(!safe)continue;
            int placed=0;
            for(var w:work){
                if(!level.getBlockState(w.floor().above()).isAir())
                    level.setBlock(w.floor().above(),Blocks.AIR.defaultBlockState(),3);
                if(level.setBlock(w.floor(),(w.trim()?Blocks.STONE_BRICKS:Blocks.SMOOTH_STONE).defaultBlockState(),3))placed++;
            }
            if(placed!=121)throw new IllegalStateException("Incomplete foundation, inspect before retrying: "+placed);
            CityStartupAdapter.publish(buildResult,new Gson().toJson(Map.of("phase","FIRST_FOUNDATION_BUILT","cells",placed,
                "x",center.x(),"y",center.y(),"z",center.z())));
            LogUtils.getLogger().info("GODONE_TRADE_FOUNDATION_BUILT blocks={} phase=FIRST_FOUNDATION market_square=11x11",placed);
            return;
        }
        LogUtils.getLogger().info("GODONE_TRADE_FOUNDATION_DEFERRED no_full_dry_safe_footprint");
    }
    private final boolean[] seen=new boolean[81];
    private void finish(){
        phase=2;
        if(origin!=null){var o=origin;origin=null;
            o.player.teleportTo(o.level,o.pos.x,o.pos.y,o.pos.z,o.yaw,o.pitch);
            o.player.setGameMode(o.mode);
            LogUtils.getLogger().info("GODONE_TRADE_VISIT_PLAYER_RESTORED");
        }
    }
    private void stop(ServerStoppingEvent e){if(origin!=null)finish();}
}
