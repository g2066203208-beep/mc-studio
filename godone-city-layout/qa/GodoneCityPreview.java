package dev.aeroprobe;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.realwalkers.city.CityPlanner;
import dev.realwalkers.city.CityStartupAdapter;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/** Godone City Preview: game-dev source registration only. No blocks or entities placed. */
@EventBusSubscriber(modid="aeroprobe")
public final class GodoneCityPreview {
    public static void register(net.neoforged.bus.api.IEventBus bus){
        dev.realwalkers.city.FlatRoadPedestrian.register(bus);
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())RoadNpcRenderer.register(bus);
        register();
    }
    public static void register(){
        CityStartupAdapter.register(true);
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
            dev.realwalkers.city.CityBoundaryRenderer.register();
    }
    private record Dot(double x,double y,double z,DustParticleOptions color){}
    private static Path result;
    private static List<Dot> dots=List.of();
    private record FrameLine(double x,double y,double z,double x2,double y2,double z2,float r,float g,float b){}
    private static volatile List<FrameLine> frameLines=List.of();
    private static volatile List<FrameLine> walls=List.of();
    private static void line(List<FrameLine> out,double x,double y,double z,double x2,double z2,Vector3f color){
        out.add(new FrameLine(Math.min(x,x2)-.12,y-.12,Math.min(z,z2)-.12,
            Math.max(x,x2)+.12,y+.12,Math.max(z,z2)+.12,color.x,color.y,color.z));
    }
    private static String label;
    private static Component legend;
    private static boolean seen;
    private static final boolean DEBUG_ZONES=Boolean.getBoolean("godone.city.debug.zones");
    @SubscribeEvent public static void started(ServerStartedEvent event){
        result=null;dots=List.of();frameLines=List.of();walls=List.of();seen=false;
        if(CityStartupAdapter.isCanonicalWorld(event.getServer()))
            result=event.getServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-city-preview-survey-v1.json");
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent event){result=null;dots=List.of();frameLines=List.of();walls=List.of();seen=false;}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var server=e.getServer();int tick=server.getTickCount();
        if(result==null||tick%8!=0||server.getPlayerCount()!=1)return;
        ServerPlayer viewer=server.getPlayerList().getPlayers().getFirst();
        if(viewer.serverLevel()!=server.overworld())return;
        if(!seen&&tick%40==0&&Files.isRegularFile(result)){
            seen=true;
            try{
                if(Files.size(result)>8_000_000)return;
                var root=JsonParser.parseString(Files.readString(result)).getAsJsonObject();
                if(!"LAYOUT_ONLY".equals(root.get("phase").getAsString()))return;
                var plan=new Gson().fromJson(root.get("plan"),CityPlanner.Plan.class);
                if(plan.seed()!=server.overworld().getSeed()||plan.cities().size()>16||!plan.deferred().isEmpty())return;
                build(plan,root.get("surveyRequired").getAsBoolean());
                com.mojang.logging.LogUtils.getLogger().info("GODONE_CITY_PREVIEW READY cities={} dots={} no_block_writes=true",plan.cities().size(),dots.size());
            }catch(Exception ex){com.mojang.logging.LogUtils.getLogger().warn("Godone City Preview refused plan",ex);}
        }
        if(!DEBUG_ZONES||dots.isEmpty())return;
        if(tick%40==0)viewer.displayClientMessage(tick%240>=120?legend:Component.literal(label),true);
        int sent=0;
        for(int i=0;i<dots.size()&&sent<320;i++){
            var d=dots.get(Math.floorMod(i+tick*5,dots.size()));
            if(viewer.distanceToSqr(d.x,d.y,d.z)>110*110)continue;
            server.overworld().sendParticles(viewer,d.color,true,d.x,d.y,d.z,1,0,0,0,0);
            sent++;
        }
    }
    private record Zone(String label,int rgb,int variant) {
        DustParticleOptions dust(){
            return new DustParticleOptions(new Vector3f(((rgb>>>16)&255)/255f,((rgb>>>8)&255)/255f,(rgb&255)/255f),2.1f);
        }
    }
    private static final List<Zone> ZONES=List.of(
        new Zone("Civic",0xf49ae9,0),new Zone("Homes",0xff8c3a,1),new Zone("Farm",0xf4c66e,2),
        new Zone("Pasture",0xb1f651,3),new Zone("Woods",0x39d480,4),new Zone("Water",0x48cbff,5));
    private static void cellMarkers(List<Dot> into,CityPlanner.Cell cell){
        var zone=ZONES.get(cell.use().ordinal());
        var color=zone.dust();
        double x=cell.point().x()*16+8,z=cell.point().z()*16+8,y=cell.elevation()+4;
        into.add(new Dot(x,y+1.3,z,color));
        int[][] points=switch(zone.variant()){
            case 0 -> new int[][]{{-2,-2},{-2,2},{2,-2},{2,2}}; // four corners
            case 1 -> new int[][]{{-2,0},{0,-2},{2,0},{0,2}};   // diamond homes
            case 2 -> new int[][]{{-3,-1},{3,-1},{-3,1},{3,1}};// parallel rows
            case 3 -> new int[][]{{-3,0},{-1,0},{1,0},{3,0}};  // open strip
            case 4 -> new int[][]{{-2,-1},{0,2},{2,-1}};      // grove
            default -> new int[][]{{-3,0},{-1,-1},{1,1},{3,0}};// wave
        };
        for(var pt:points)into.add(new Dot(x+pt[0],y,z+pt[1],color));
    }
    private static void wallPreview(List<FrameLine> into,CityPlanner.Edge edge,int ground,boolean gate){
        var p=edge.point();
        boolean xAxis=edge.side()==CityPlanner.Side.NORTH||edge.side()==CityPlanner.Side.SOUTH;
        int x=p.x()*16+(edge.side()==CityPlanner.Side.EAST?16:0);
        int z=p.z()*16+(edge.side()==CityPlanner.Side.SOUTH?16:0);
        for(int offset=0;offset<16;offset+=2){
            if(gate && offset>=6&&offset<10)continue;
            double h=gate&&(offset==4||offset==10)?3.8:offset%4==0?3.4:2.75;
            double a=offset,b=offset+2;
            float color=(offset%4==0?.42f:.36f);
            into.add(xAxis?new FrameLine(x+a,ground-.75,z-.52,x+b,ground+h,z+.52,color,color+.025f,color+.08f)
                          :new FrameLine(x-.52,ground-.75,z+a,x+.52,ground+h,z+b,color,color+.025f,color+.08f));
        }
    }
    private static void build(CityPlanner.Plan plan,boolean estimated){
        var all=new ArrayList<Dot>();
        var lines=new ArrayList<FrameLine>();
        var mesh=new ArrayList<FrameLine>();
        var labels=new ArrayList<String>();
        for(var city:plan.cities()){
            var grade=new HashMap<CityPlanner.Point,Integer>();
            for(var c:city.cells()){grade.put(c.point(),c.elevation());cellMarkers(all,c);}

            double plane=city.cells().stream().mapToInt(CityPlanner.Cell::elevation).max().orElseThrow()+7;
            for(var cell:city.cells()){
                double cx=cell.point().x()*16+8,cz=cell.point().z()*16+8;
                int rgb=ZONES.get(cell.use().ordinal()).rgb();
                var tone=new Vector3f(((rgb>>>16)&255)/255f,((rgb>>>8)&255)/255f,(rgb&255)/255f);
                line(lines,cx-2,plane+.15,cz,cx+2,cz,tone);
                line(lines,cx,plane+.15,cz-2,cx,cz+2,tone);
            }
            var gate=new DustParticleOptions(new Vector3f(1,1,.18f),2f);
            labels.add(city.id()+" ("+city.cells().size()+" chunks)");
            for(var edge:city.enclosure()){
                var p=edge.point();
                int x=p.x()*16,z=p.z()*16,y=grade.get(p)+2;
                boolean door=edge.equals(city.gate());
                if(DEBUG_ZONES)wallPreview(mesh,edge,grade.get(p),door);
                if(door) {
                    double gx=x+(edge.side()==CityPlanner.Side.EAST?16:edge.side()==CityPlanner.Side.WEST?0:8);
                    double gz=z+(edge.side()==CityPlanner.Side.SOUTH?16:edge.side()==CityPlanner.Side.NORTH?0:8);
                    all.add(new Dot(gx,y+2,gz,gate));
                }
            }
        }
            
        dots=List.copyOf(all);
        walls=List.copyOf(mesh);
        frameLines=List.copyOf(lines);
        var key=Component.literal("Godone zones | ");
        key.append(Component.literal("Gate").withColor(0xffff2e));
        for(var zone:ZONES)key.append(Component.literal("  /  ")).append(Component.literal(zone.label()).withColor(zone.rgb()));
        legend=key;
        label="Godone | "+String.join(" • ",labels)+(estimated?" | estimated survey":" | native survey");
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Lines {
        private static final com.mojang.blaze3d.vertex.ByteBufferBuilder MEMORY=
            new com.mojang.blaze3d.vertex.ByteBufferBuilder(65536);
        private static final net.minecraft.client.renderer.MultiBufferSource.BufferSource BUFFERS=
            net.minecraft.client.renderer.MultiBufferSource.immediate(MEMORY);
        @SubscribeEvent public static void render(net.neoforged.neoforge.client.event.RenderLevelStageEvent e){
            if(e.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL
                ||(walls.isEmpty()&&frameLines.isEmpty()))return;
            var stack=new com.mojang.blaze3d.vertex.PoseStack();var eye=e.getCamera().getPosition();
            var type=net.minecraft.client.renderer.RenderType.lines();
            stack.pushPose();
            try {
                // AFTER_LEVEL runs after LevelRenderer restores the RenderSystem view matrix.
                stack.mulPose(e.getModelViewMatrix());
                stack.translate(-eye.x,-eye.y,-eye.z);
                var wallType=net.minecraft.client.renderer.RenderType.debugFilledBox();
                var fill=BUFFERS.getBuffer(wallType);
                int drawn=0;
                for(var p:walls){
                    if(Math.abs(p.x-eye.x)>140||Math.abs(p.z-eye.z)>140)continue;
                    net.minecraft.client.renderer.LevelRenderer.addChainedFilledBoxVertices(stack,fill,p.x,p.y,p.z,p.x2,p.y2,p.z2,p.r,p.g,p.b,1);
                    if(++drawn>=900)break;
                }
                BUFFERS.endBatch(wallType);
                var consumer=BUFFERS.getBuffer(type);
                int sent=0;
                for(var p:DEBUG_ZONES?frameLines:List.<FrameLine>of()){
                    if(Math.abs(p.x-eye.x)>140||Math.abs(p.z-eye.z)>140)continue;
                    net.minecraft.client.renderer.LevelRenderer.renderLineBox(stack,consumer,p.x,p.y,p.z,p.x2,p.y2,p.z2,p.r,p.g,p.b,1);
                    if(++sent>=900)break;
                }
                BUFFERS.endBatch(type);
            } finally {stack.popPose();}
        }
    }
}
