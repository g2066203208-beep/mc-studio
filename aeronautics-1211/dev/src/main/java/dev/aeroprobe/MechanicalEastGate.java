package dev.aeroprobe;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import com.mojang.logging.LogUtils;

/** Native wall/gate starter. Only this small approved rectangle; no cloned save or modded-block fallback. */
@EventBusSubscriber(modid="aeroprobe")
public final class MechanicalEastGate {
    private static final int X=-8680, Z=12600, ZA=12586,ZB=12615;
    private static final Path ARM=Path.of(".mechanical-east-gate"), OUT=Path.of("evidence/mechanical-east-gate-proof.txt"),
      JOURNAL=Path.of("evidence/mechanical-east-gate-changes.tsv"), VISIBLE=Path.of(".mechanical-east-view");
    private static final List<ChunkPos> chunks=new ArrayList<>();
    private static final Set<ChunkPos> pinned=new HashSet<>();
    private static final TicketType<ChunkPos> GATE_TICKET=TicketType.create("qicheng_mechanical_gate",Comparator.comparingLong(ChunkPos::toLong));
    private static void release(ServerLevel w){
        for(var c:pinned)w.getChunkSource().removeRegionTicket(GATE_TICKET,c,2,c);
        pinned.clear();
    }
    private static final List<Change> edits=new ArrayList<>();
    private static final Map<BlockPos,BlockState> target=new LinkedHashMap<>();
    private static int phase, load, applied, y, shown;
    private static volatile boolean camera;
    private static ServerPlayer actor;
    private static Vec3 old;
    private static long day,time;
    private static boolean flight,mayfly,invulnerable;
    private static float yaw,pitch;
    private static final Set<String> NATURAL=Set.of("grass_block","dirt","coarse_dirt","stone","andesite","granite","diorite","tuff","sand","gravel","mud","clay","short_grass","tall_grass","fern","large_fern","dandelion","poppy","azure_bluet","oxeye_daisy","cornflower","seagrass","dead_bush","moss_block");
    private record Change(BlockPos p,BlockState before,BlockState after) {}
    private static BlockState deco(String name){
        Block b=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdeco",name));
        if(b==Blocks.AIR)throw new IllegalStateException("Create Deco block not registered: "+name);
        return b.defaultBlockState();
    }
    private static int ground(ServerLevel w,int x,int z){
        var chunk=w.getChunk(x>>4,z>>4);
        int top=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
        // This is an exact-footprint replay of the journaled work site. A connected-metal
        // face surviving the interrupted readback is construction, not natural ground.
        if(Files.isRegularFile(Path.of("evidence/mechanical-east-gate-journal-r3.tsv"))){
            for(int k=top;k>=100;k--){
                var b=chunk.getBlockState(new BlockPos(x,k,z));
                if(b.isAir()||"createdeco".equals(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace()))continue;
                return k;
            }
        }
        return top;
    }
    private static void set(int x,int yy,int z,BlockState s){target.put(new BlockPos(x,yy,z),s);}
    private static boolean samePlacement(BlockState seen,BlockState wanted){
        if(seen==wanted)return true;
        return seen.getBlock()==wanted.getBlock()&&"createdeco".equals(BuiltInRegistries.BLOCK.getKey(wanted.getBlock()).getNamespace());
    }
    private static void preflight(ServerLevel w)throws Exception{
        var brick=deco("dusk_bricks");var scarlet=deco("scarlet_bricks");
        var sheet=deco("industrial_iron_sheet_metal");var brass=deco("brass_sheet_metal");
        var lamp=deco("yellow_brass_lamp");var air=Blocks.AIR.defaultBlockState();
        var center=new ArrayList<Integer>();
        for(int x=X-5;x<=X+5;x++)for(int z=Z-4;z<=Z+4;z++)center.add(ground(w,x,z));
        Collections.sort(center);y=center.get(center.size()/2);
        if(Files.isRegularFile(Path.of("evidence/mechanical-east-gate-journal-r3.tsv"))&&Math.abs(y-117)<=1)y=117;
        if(y<110||y>127)throw new IllegalStateException("unexpected real gate elevation "+y);
        for(int z=ZA;z<=ZB;z++)for(int x=X-2;x<=X+2;x++){
            int g=ground(w,x,z); int offset=Math.abs(z-Z);
            if(g<108||g>131||!w.getFluidState(new BlockPos(x,g,z)).isEmpty())throw new IllegalStateException("wall footing needs a new grade "+x+","+z+","+g);
            for(int k=g;k<=y+15;k++){
                if(offset<=4&&k<=y+8)continue;
                boolean metal=(k==y+9||k==y+13||k==y+15||offset%8==0&&x==X+2);
                set(x,k,z,metal?sheet:k==y+10?scarlet:brick);
            }
        }
        for(int side:new int[]{-1,1}){
            int middle=Z+9*side;
            for(int z=middle-3;z<=middle+3;z++)for(int x=X-4;x<=X+4;x++){
                int g=ground(w,x,z);
                for(int k=g;k<=y+20;k++){
                    boolean outside=x==X-4||x==X+4||z==middle-3||z==middle+3;
                    if(!outside&&k>y+3&&k<y+17)continue;
                    boolean corner=(x==X-4||x==X+4)&&(z==middle-3||z==middle+3);
                    set(x,k,z,(corner||k==y+18||k==y+20)?sheet:k==y+17?scarlet:brick);
                }
                if(x==X+4&&(z==middle-2||z==middle+2))set(x,y+6,z,lamp);
            }
            for(int k=y+1;k<=y+10;k++)set(X+3,k,Z+5*side,k==y+5?lamp:brass);
        }
        for(int z=Z-4;z<=Z+4;z++)for(int x=X-8;x<=X+8;x++){
            int g=ground(w,x,z);
            if(Math.abs(g-y)>4)throw new IllegalStateException("gate approach needs a new grade "+x+","+z+","+g+" vs "+y);
            for(int k=Math.min(g,y);k<y;k++)set(x,k,z,brick);
            set(x,y,z,offsetFloor(x,z)?sheet:scarlet);
            for(int k=y+1;k<=y+8;k++)set(x,k,z,air);
        }
        for(int dz=-4;dz<=4;dz++)set(X+3,y+9,Z+dz,brass);
        var note=new StringBuilder("x\ty\tz\told\tnew\n");
        for(var e:target.entrySet()){
            var pos=e.getKey();var before=w.getBlockState(pos);var after=e.getValue();
            if(samePlacement(before,after))continue;
            var id=BuiltInRegistries.BLOCK.getKey(before.getBlock());
            if(!before.isAir()&&(!id.getNamespace().equals("minecraft")||!NATURAL.contains(id.getPath())||before.hasBlockEntity()||!before.getFluidState().isEmpty()))
                throw new IllegalStateException("protected original block "+id+" @ "+pos);
            edits.add(new Change(pos,before,after));
            note.append(pos.getX()).append('\t').append(pos.getY()).append('\t').append(pos.getZ()).append('\t').append(before).append('\t').append(after).append('\n');
        }
        if(edits.size()<1000||edits.size()>11000)throw new IllegalStateException("unexpected gate plan size "+edits.size());
        Files.writeString(JOURNAL,note,StandardOpenOption.CREATE_NEW);
    }
    private static boolean offsetFloor(int x,int z){return Math.abs(z-Z)==4||x%5==0;}
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
        if(phase>=5||!Boolean.getBoolean("realwalkers.mechanicalEastGate")||!Files.isRegularFile(ARM))return;
        var srv=ev.getServer();var w=srv.overworld();
        if(srv.isDedicatedServer()||srv.getPlayerCount()!=1||srv.getTickCount()<100||w.getSeed()!=162601||!"Qicheng".equals(srv.getWorldData().getLevelName()))return;
        try {
            if(phase==0){
                if(Files.exists(JOURNAL)||Files.exists(OUT))throw new IllegalStateException("gate evidence exists; do not blindly replay");
                for(int x=(X-9)>>4;x<=(X+9)>>4;x++)for(int z=(ZA-1)>>4;z<=(ZB+1)>>4;z++)chunks.add(new ChunkPos(x,z));
                phase=1;
            }
            if(phase==1){
                if(load<chunks.size()){
                    var c=chunks.get(load++);
                    w.getChunkSource().addRegionTicket(GATE_TICKET,c,2,c);
                    pinned.add(c);
                    w.getChunk(c.x,c.z);
                    return;
                }
                preflight(w);phase=2;
            }
            if(phase==2){
                var living=w.getEntitiesOfClass(LivingEntity.class,new AABB(X-9,y-4,ZA,X+10,y+22,ZB+1));
                if(living.stream().anyMatch(e->edits.stream().anyMatch(c->!c.after.isAir()&&e.getBoundingBox().intersects(new AABB(c.p))))){
                    if(++shown>180)throw new IllegalStateException("living entity within footprint");
                    return;
                }
                for(int end=Math.min(applied+360,edits.size());applied<end;applied++){
                    var c=edits.get(applied);
                    if(w.getBlockState(c.p)!=c.before||!w.setBlock(c.p,c.after,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                        throw new IllegalStateException("stale placement "+c.p);
                }
                if(applied<edits.size())return;
                for(var b:target.entrySet())if(!samePlacement(w.getBlockState(b.getKey()),b.getValue()))throw new IllegalStateException("readback mismatch "+b.getKey()+" expected "+b.getValue()+" observed "+w.getBlockState(b.getKey()));
                for(int x=X-8;x<=X+8;x++)for(int z=Z-4;z<=Z+4;z++)
                    for(int k=1;k<=8;k++){var b=new BlockPos(x,y+k,z);if(!w.getBlockState(b).getCollisionShape(w,b).isEmpty())
                        throw new IllegalStateException("gate blocked "+b);}
                Files.writeString(OUT,"VERIFIED East gate and 30-block facade, 9 wide x 8 clear, floor Y="+y+", changed="+applied+
                    ", Create Deco="+edits.stream().filter(c->BuiltInRegistries.BLOCK.getKey(c.after.getBlock()).getNamespace().equals("createdeco")).count()+"\n",StandardOpenOption.CREATE_NEW);
                LogUtils.getLogger().info("MECH_EAST_GATE physical block readback passed: {} changes at Y{}",applied,y);
                phase=3;
            }
            if(phase==3){
                actor=srv.getPlayerList().getPlayers().getFirst();
                if(actor.isPassenger())actor.stopRiding();
                old=actor.position();yaw=actor.getYRot();pitch=actor.getXRot();day=w.getDayTime();time=w.getGameTime();
                var ab=actor.getAbilities();flight=ab.flying;mayfly=ab.mayfly;invulnerable=ab.invulnerable;
                ab.flying=true;ab.mayfly=true;ab.invulnerable=true;actor.onUpdateAbilities();
                w.setDayTime(4500);
                actor.connection.teleport(X+31.5,y+11,Z-16.5,65,15);
                camera=true;phase=4;
            }
        }catch(Exception ex){
            if(phase<3)for(int i=applied-1;i>=0;i--){var c=edits.get(i);if(samePlacement(w.getBlockState(c.p),c.after))w.setBlock(c.p,c.before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
            phase=5;release(w);
            LogUtils.getLogger().error("MECH_EAST_GATE stopped",ex);
            try{Files.writeString(OUT,"STOPPED "+ex+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception ignored){}
        }
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class View {
        private static int stable;
        @SubscribeEvent public static void check(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){
            if(!camera||Files.exists(VISIBLE))return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            var q=new BlockPos(X,y+3,Z);
            boolean ready=mc.player!=null&&mc.screen==null&&Math.abs(mc.player.getX()-(X+31.5))<2
              &&mc.levelRenderer.isSectionCompiled(q)&&mc.levelRenderer.countRenderedSections()>=30;
            if(ready)stable++;else stable=0;
            if(stable==45)try{Files.writeString(VISIBLE,"gameplay camera ready\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
        }
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent ev){
        var w=ev.getServer().overworld();release(w);
        if(actor==null||old==null)return;
        actor.connection.teleport(old.x,old.y,old.z,yaw,pitch);
        var ab=actor.getAbilities();ab.flying=flight;ab.mayfly=mayfly;ab.invulnerable=invulnerable;actor.onUpdateAbilities();
        w.setDayTime(day+Math.max(0,w.getGameTime()-time));
    }
}
