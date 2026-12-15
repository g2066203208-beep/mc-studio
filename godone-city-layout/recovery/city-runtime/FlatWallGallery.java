package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

/** Actual blocks in the canonical dev superflat, one opt-in two-column gallery. */
public final class FlatWallGallery {
    public static final String FLAG="godone.flatWallGallery";
    private static final int FIRST_Z=-40, STEP=16, WOOD_X=-74, CREATE_X=-26;
    private static final int BUDGET=192;
    private final ArrayDeque<Map.Entry<BlockPos,BlockState>> queue=new ArrayDeque<>();
    private final List<Slot> slots=new ArrayList<>();
    private final Map<WallModules.Material,BlockState> wood=new EnumMap<>(WallModules.Material.class);
    private final Map<WallModules.Material,BlockState> mechanical=new EnumMap<>(WallModules.Material.class);
    private static volatile ServerLevel completed;
    public static boolean captureReady(ServerLevel world){return completed==world;}
    private MinecraftServer owner;
    private ServerLevel level;
    private int job, floor, writes, matched;
    private record Example(WallModules.Kind kind,int rotation,boolean mirror,int dx,int dz){}
    private record Slot(String label,List<Example> pieces){}
    public static void register(){
        if(!Boolean.getBoolean(FLAG))return;
        var entry=new FlatWallGallery();
        NeoForge.EVENT_BUS.addListener(entry::start);
        NeoForge.EVENT_BUS.addListener(entry::tick);
        NeoForge.EVENT_BUS.addListener(entry::stop);
    }
    private void add(WallModules.Kind k,int rot,boolean mirror,int dx,int dz){
        slots.add(new Slot(k.name()+(rot==0?"":" "+"NESW".charAt(rot))+(mirror?" MIRROR":""),List.of(new Example(k,rot,mirror,dx,dz))));
    }
    private void start(ServerStartedEvent e){
        var s=e.getServer();
        if(!CityStartupAdapter.isCanonicalWorld(s))return;
        var w=s.overworld();
        if(!(w.getChunkSource().getGenerator() instanceof FlatLevelSource flat))return;
        try{
            palette(wood,"minecraft:cobblestone","minecraft:stone_bricks","minecraft:stripped_oak_log","minecraft:oak_planks","minecraft:oak_slab","minecraft:mossy_stone_bricks");
            palette(mechanical,"create:industrial_iron_block","create:andesite_casing","create:brass_casing","create:industrial_iron_block","minecraft:polished_andesite_slab","create:andesite_casing");
            floor=flat.getBaseHeight(-48,FIRST_Z,Heightmap.Types.WORLD_SURFACE_WG,w,w.getChunkSource().randomState());
            if(floor<=w.getMinBuildHeight()||floor+12>=w.getMaxBuildHeight())throw new IllegalArgumentException("No stable flat surface");
            slots.clear();queue.clear();job=writes=matched=0;
            add(WallModules.Kind.STRAIGHT,0,false,-6,0);
            add(WallModules.Kind.SHORT,0,false,-7,0);
            for(int rotation=0;rotation<4;rotation++){
                var pieces=new ArrayList<Example>();
                pieces.add(new Example(WallModules.Kind.INNER_CORNER,rotation,false,-15,0));
                pieces.add(new Example(WallModules.Kind.INNER_CORNER,rotation,true,-5,0));
                pieces.add(new Example(WallModules.Kind.OUTER_CORNER,rotation,false,5,0));
                pieces.add(new Example(WallModules.Kind.OUTER_CORNER,rotation,true,15,0));
                slots.add(new Slot("90 DEG "+"NESW".charAt(rotation)+" INSIDE/OUTSIDE + MIRRORS",pieces));
            }
            add(WallModules.Kind.RISE,0,false,-7,0);
            add(WallModules.Kind.FALL,0,false,-7,0);
            add(WallModules.Kind.HIGH_STEP,0,false,-7,0);
            slots.add(new Slot("CORNER + LOW/HIGH SEAM",List.of(
                new Example(WallModules.Kind.INNER_CORNER,0,false,-10,1),
                new Example(WallModules.Kind.HIGH_STEP,0,false,-7,0))));
            add(WallModules.Kind.ROAD_GATE,0,false,0,0);
            add(WallModules.Kind.WICKET,0,false,0,0);
            add(WallModules.Kind.BRIDGE_HEAD,0,false,0,0);
            add(WallModules.Kind.END,0,false,0,0);
            add(WallModules.Kind.BUTTRESS,0,false,0,0);
            add(WallModules.Kind.TOWER,0,false,0,0);
            add(WallModules.Kind.ASSEMBLED,0,false,0,0);
            completed=null;owner=s;level=w;
            LogUtils.getLogger().info("GODONE_FLAT_WALL_GALLERY_ARMED rows={} axis=Z wood_x={} create_x={} z_first={} z_last={} y={}",slots.size(),WOOD_X,CREATE_X,FIRST_Z,FIRST_Z-STEP*(slots.size()-1),floor);
        }catch(RuntimeException ex){LogUtils.getLogger().warn("GODONE_FLAT_WALL_GALLERY_REFUSED",ex);}
    }
    private static BlockState block(String id){
        var key=ResourceLocation.parse(id);
        if(!BuiltInRegistries.BLOCK.containsKey(key))throw new IllegalArgumentException("Required native block missing: "+id);
        return BuiltInRegistries.BLOCK.get(key).defaultBlockState();
    }
    private static void palette(Map<WallModules.Material,BlockState> p,String foot,String core,String trim,String walk,String slab,String support){
        p.put(WallModules.Material.FOOT,block(foot));p.put(WallModules.Material.CORE,block(core));
        p.put(WallModules.Material.TRIM,block(trim));p.put(WallModules.Material.WALK,block(walk));
        p.put(WallModules.Material.SUPPORT,block(support));
        var b=block(slab);
        p.put(WallModules.Material.SLAB_LOWER,b.setValue(SlabBlock.TYPE,SlabType.BOTTOM));
        p.put(WallModules.Material.SLAB_UPPER,b.setValue(SlabBlock.TYPE,SlabType.TOP));
    }
    private void tick(ServerTickEvent.Post e){
        if(e.getServer()!=owner||owner==null||owner.getPlayerCount()==0)return;
        if(owner.getTickCount()%20==0){
            for(var viewer:owner.getPlayerList().getPlayers()){
                if(viewer.serverLevel()!=level||viewer.getX()<-97||viewer.getX()>-4)continue;
                int i=(int)Math.round((FIRST_Z-viewer.getZ())/STEP);
                if(i>=0&&i<slots.size())viewer.displayClientMessage(
                    Component.literal("W  Qicheng   |   "+(i+1)+"  "+slots.get(i).label+"   |   Create  E"),true);
            }
        }
        if(queue.isEmpty()){
            if(job>=slots.size()||owner.getTickCount()%5!=0)return;
            try { prepare(slots.get(job),FIRST_Z-job*STEP); }
            catch(IllegalStateException ex){LogUtils.getLogger().warn("GODONE_FLAT_WALL_GALLERY_STOP row={} reason={}",job+1,ex.getMessage());owner=null;return;}
            job++;
        }
        for(int i=0;i<BUDGET&&!queue.isEmpty();i++){
            var entry=queue.removeFirst();
            if(!level.setBlock(entry.getKey(),entry.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)){
                LogUtils.getLogger().warn("GODONE_FLAT_WALL_GALLERY_STOP unable to place {}",entry.getKey());
                queue.clear();owner=null;return;
            }
            writes++;
        }
        if(queue.isEmpty()){
            LogUtils.getLogger().info("GODONE_FLAT_WALL_GALLERY_ROW row={} type={}",job,slots.get(job-1).label);
            if(job==slots.size()){completed=level;LogUtils.getLogger().info("GODONE_FLAT_WALL_GALLERY_READY rows={} placed={} matched={}",job,writes,matched);}
        }
    }
    private void prepare(Slot slot,int z){
        var wanted=new LinkedHashMap<BlockPos,BlockState>();
        build(wanted,wood,WOOD_X,z,slot);
        build(wanted,mechanical,CREATE_X,z,slot);
        // Check full paired footprint before either side writes; only air or exactly matching past samples.
        for(var entry:wanted.entrySet()){
            var p=entry.getKey();var state=level.getBlockState(p);
            if(state==entry.getValue()){matched++;continue;}
            if(!state.isAir())throw new IllegalStateException("Would overwrite "+state+" at "+p);
        }
        // No separate world and no permanent force-load tickets. All native positions share current flat.
        wanted.forEach((p,state)->{if(level.getBlockState(p)!=state)queue.add(Map.entry(p,state));});
    }
    private void build(Map<BlockPos,BlockState> m,Map<WallModules.Material,BlockState> p,int x,int z,Slot slot){
        for(var ex:slot.pieces)WallModules.make(ex.kind,ex.rotation,ex.mirror).blocks().forEach((pos,state)->{
            // The assembled platform floats at flat-ground level rather than overwriting native grass.
            int base=slot.label.equals("ASSEMBLED")?floor+1:floor;
            m.put(new BlockPos(x+ex.dx+pos.x(),base+pos.y(),z+ex.dz+pos.z()),p.get(state));
        });
        if(slot.label.equals("BRIDGE_HEAD")){
            // Sealed shallow water specimen: only a small local bridge demonstration, no open water edits.
            for(int dx=-3;dx<=3;dx++)for(int dz=-2;dz<=4;dz++)for(int dy=0;dy<=1;dy++){
                var pos=new BlockPos(x+dx,floor+dy,z+dz);
                boolean edge=dx==-3||dx==3||dz==-2||dz==4;
                m.putIfAbsent(pos,dy==0||edge?p.get(WallModules.Material.FOOT):block("minecraft:water"));
            }
        }
    }
    private void stop(ServerStoppingEvent e){if(e.getServer()==owner){completed=null;queue.clear();owner=null;level=null;}}
}
