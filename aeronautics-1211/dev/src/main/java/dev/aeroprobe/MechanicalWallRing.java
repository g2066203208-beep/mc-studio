package dev.aeroprobe;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.mojang.logging.LogUtils;

@EventBusSubscriber(modid="aeroprobe")
public final class MechanicalWallRing {
    private static final Path ARM=Path.of(".mechanical-wall-ring"), DONE=Path.of("evidence/mechanical-full-wall-proof.txt"),
        JOURNAL=Path.of("evidence/mechanical-full-wall-journal.tsv"), PROGRESS=Path.of("evidence/mechanical-full-wall-progress.tsv"),
        READY=Path.of(".mechanical-full-wall-view");
    private static final TicketType<ChunkPos> TICKET=TicketType.create("qicheng_mechanical_ring",Comparator.comparingLong(ChunkPos::toLong));
    private static final Set<String> GROUND=Set.of("grass_block","dirt","coarse_dirt","stone","andesite","granite","diorite","tuff","sand","gravel","mud","clay","moss_block","rooted_dirt","podzol","calcite","dripstone_block","sandstone");
    private static final Set<String> VEGETATION=Set.of("short_grass","tall_grass","fern","large_fern","dandelion","poppy","azure_bluet","oxeye_daisy","cornflower","seagrass","tall_seagrass","dead_bush","vine","lily_pad","blue_orchid","allium","lilac","rose_bush","peony","sunflower","pink_petals","brown_mushroom","red_mushroom","sugar_cane","bamboo_sapling");
    private record Site(int x,int z,int roof,int role) {}
    private record Edit(BlockPos p,BlockState old,BlockState next) {}
    private static final Map<ChunkPos,List<Site>> plan=new LinkedHashMap<>();
    private static Iterator<Map.Entry<ChunkPos,List<Site>>> it;
    private static final Set<Long> footprint=new HashSet<>();
    private static final Set<ChunkPos> completed=new HashSet<>();
    private static List<Edit> edits=List.of();
    private static ChunkPos pin;
    private static int apply,built,count,phase,blockedTicks;
    private static int testedWaterArches;
    private static boolean released;
    private static BlockState brick,trim,metal;
    private static ServerPlayer viewer;
    private static Vec3 old;
    private static long oldDay,oldGame;
    private static boolean flying,mayfly,invulnerable;
    private static float oldYaw,oldPitch;
    private static volatile boolean camera;
    private static BlockState deco(String s){
        var b=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdeco",s));
        if(b==Blocks.AIR)throw new IllegalStateException("missing official Create Deco: "+s);
        return b.defaultBlockState();
    }
    private static boolean isWood(String name){return name.endsWith("_log")||name.endsWith("_wood")||name.endsWith("_leaves")||name.endsWith("_stem")||name.endsWith("_roots");}
    private static boolean same(BlockState a,BlockState b){return a==b||a.getBlock()==b.getBlock();}
    private static boolean moveWildMob(ServerLevel w, LivingEntity e){
        if(!(e instanceof Mob m)||m instanceof AbstractVillager||m.isVehicle()||m.isPassenger()
          ||m.isLeashed()||m.hasCustomName()||(m instanceof TamableAnimal pet&&pet.isTame()))return false;
        int cx=e.blockPosition().getX(),cz=e.blockPosition().getZ();
        for(int r=4;r<=13;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            int x=cx+dx,z=cz+dz;
            if(footprint.contains(new BlockPos(x,0,z).asLong())||!w.hasChunk(x>>4,z>>4))continue;
            int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            var below=new BlockPos(x,y-1,z);var floor=w.getBlockState(below);
            if(Math.abs(y-e.getY())>8||!GROUND.contains(BuiltInRegistries.BLOCK.getKey(floor.getBlock()).getPath())
               ||!w.getFluidState(below).isEmpty()||!w.getFluidState(below.above()).isEmpty())continue;
            var box=e.getBoundingBox().move(x+.5-e.getX(),y-e.getY(),z+.5-e.getZ());
            if(!w.noCollision(e,box)||!w.getEntitiesOfClass(LivingEntity.class,box,e2->e2!=e).isEmpty())continue;
            e.teleportTo(x+.5,y,z+.5);
            LogUtils.getLogger().info("MECH_RING safely moved {} clear of construction",BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
            return true;
        }
        return false;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(phase>=5||!Boolean.getBoolean("realwalkers.mechanicalWallRing")||!Files.isRegularFile(ARM))return;
        var s=e.getServer(); var w=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||w.getSeed()!=162601||
           !"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try {
            if(phase==0){
                if(!Files.readString(Path.of("evidence/mechanical-east-gate-proof.txt")).startsWith("VERIFIED"))
                    throw new IllegalStateException("existing gate not verified");
                boolean resume=Boolean.getBoolean("realwalkers.mechanicalWallResume");
                if(Files.exists(DONE))throw new IllegalStateException("previous stop must be archived first");
                if(resume&&Files.isRegularFile(PROGRESS)&&Files.isRegularFile(JOURNAL)){
                    for(String l:Files.readAllLines(PROGRESS).stream().skip(1).toList()){
                        var t=l.split("\t");
                        var q=new ChunkPos(Integer.parseInt(t[0]),Integer.parseInt(t[1]));
                        if(!completed.add(q))throw new IllegalStateException("duplicate saved checkpoint "+q);
                        count+=Integer.parseInt(t[2]);built+=Integer.parseInt(t[3]);
                    }
                    var oldLog=Files.readAllLines(JOURNAL);var keep=new StringBuilder(oldLog.getFirst()+"\n");
                    int n=0;
                    for(String l:oldLog.stream().skip(1).toList()){
                        var t=l.split("\t");
                        var q=new ChunkPos(Integer.parseInt(t[0])>>4,Integer.parseInt(t[2])>>4);
                        if(completed.contains(q)){keep.append(l).append('\n');n++;}
                    }
                    if(n!=built)throw new IllegalStateException("checkpoint journal disagrees");
                    Files.writeString(JOURNAL,keep.toString(),StandardOpenOption.TRUNCATE_EXISTING);
                }else{
                    if(Files.exists(PROGRESS)||Files.exists(JOURNAL))throw new IllegalStateException("previous ring evidence exists; do not blindly repeat");
                    Files.writeString(PROGRESS,"chunkX\tchunkZ\tverifiedColumns\tnewBlocks\n",StandardOpenOption.CREATE_NEW);
                    Files.writeString(JOURNAL,"x\ty\tz\told\tnew\n",StandardOpenOption.CREATE_NEW);
                }
                brick=deco("dusk_bricks");trim=deco("scarlet_bricks");metal=deco("industrial_iron_sheet_metal");
                for(String line:Files.readAllLines(Path.of("mechanical-full-wall.tsv"))){
                    var cells=line.split("\t"); if(cells.length!=4)throw new IllegalStateException("unexpected wall row");
                    int x=Integer.parseInt(cells[0]),z=Integer.parseInt(cells[1]),yy=Integer.parseInt(cells[2]),kind=Integer.parseInt(cells[3]);
                    var b=new BlockPos(x,0,z);
                    if(x < -9040||x> -8624||z<12256||z>12720||yy<105||yy>163||kind<1||kind>3||
                       (-8684<=x&&x<=-8676&&12586<=z&&z<=12615)||!footprint.add(b.asLong()))
                      throw new IllegalStateException("wall spot outside approved envelope: "+line);
                    plan.computeIfAbsent(new ChunkPos(b),k->new ArrayList<>()).add(new Site(x,z,yy,kind));
                }
                if(footprint.size()!=4326||plan.size()>160)throw new IllegalStateException("incomplete city wall manifest");
                it=plan.entrySet().stream().filter(x->!completed.contains(x.getKey())).iterator();phase=1;
                LogUtils.getLogger().info("MECH_RING started: {} masonry columns in {} native chunks",footprint.size(),plan.size());
            }
            if(phase==1){
                if(pin==null&&it.hasNext()){
                    var row=it.next();pin=row.getKey(); w.getChunkSource().addRegionTicket(TICKET,pin,2,pin);
                    var chunk=w.getChunk(pin.x,pin.z);
                    var out=new ArrayList<Edit>();
                    var journal=new StringBuilder();
                    for(var p:row.getValue()){
                        int surface=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.x&15,p.z&15);
                        int soil=surface;
                        for(;soil>55;soil--){
                            var b=chunk.getBlockState(new BlockPos(p.x,soil,p.z));
                            if(GROUND.contains(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath()))break;
                        }
                        if(soil<=55||surface-soil>52||surface<75||surface>147)throw new IllegalStateException("site requires a custom foundation "+p+" surface="+surface+" soil="+soil);
                        boolean river=!chunk.getBlockState(new BlockPos(p.x,surface,p.z)).getFluidState().isEmpty();
                        if(river)testedWaterArches++;
                        int crown=Math.max(p.roof,soil+11);
                        int bottom=river?surface+1:soil;
                        for(int y=bottom;y<=crown;y++){
                            var q=new BlockPos(p.x,y,p.z);var before=chunk.getBlockState(q);
                            var id=BuiltInRegistries.BLOCK.getKey(before.getBlock());
                            if(before.hasBlockEntity()||!before.getFluidState().isEmpty())throw new IllegalStateException("protected block or fluid "+id+" "+q);
                            boolean wood=id.getNamespace().equals("minecraft")&&isWood(id.getPath());
                            if(wood&& !id.getPath().endsWith("_leaves"))continue; // keep intact trunks
                            if(!before.isAir()&&!(id.getNamespace().equals("minecraft")&&(GROUND.contains(id.getPath())||VEGETATION.contains(id.getPath())||before.canBeReplaced()||wood)))
                                throw new IllegalStateException("protecting existing block "+id+" "+q);
                            var next=y==crown||y==crown-3||p.role==3&&(Math.floorMod(p.x+p.z,5)==0)
                               ?metal:y==crown-4?trim:brick;
                            if(same(before,next))continue;
                            out.add(new Edit(q,before,next));
                            journal.append(q.getX()).append('\t').append(q.getY()).append('\t').append(q.getZ()).append('\t').append(before).append('\t').append(next).append('\n');
                        }
                    }
                    if(out.size()>4300)throw new IllegalStateException("chunk wall work exceeds expected budget: "+pin);
                    Files.writeString(JOURNAL,journal,StandardOpenOption.APPEND);
                    edits=out;apply=0;blockedTicks=0;
                }
                if(pin!=null){
                    for(int end=Math.min(apply+260,edits.size());apply<end;apply++){
                        var q=edits.get(apply);
                        var eAt=w.getEntitiesOfClass(LivingEntity.class,new AABB(q.p));
                        if(!eAt.isEmpty()&&!eAt.stream().allMatch(m->moveWildMob(w,m))){
                            if(++blockedTicks>200)throw new IllegalStateException("living mob in wall footprint "+q.p);
                            return;
                        }
                        if(!same(w.getBlockState(q.p),q.old)||!w.setBlock(q.p,q.next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                            throw new IllegalStateException("changed construction block "+q.p);
                    }
                    if(apply<edits.size())return;
                    for(var q:edits)if(!same(w.getBlockState(q.p),q.next))throw new IllegalStateException("physical wall mismatch "+q.p);
                    int n=plan.get(pin).size();
                    Files.writeString(PROGRESS,pin.x+"\t"+pin.z+"\t"+n+"\t"+edits.size()+"\n",StandardOpenOption.APPEND);
                    count+=n;built+=edits.size();unpin(w);edits=List.of();apply=0;
                    if(it.hasNext())return;
                }
                if(count!=4326||built<35000)throw new IllegalStateException("wall readback incomplete: "+count+" "+built);
                var data=s.getWorldPath(LevelResource.ROOT).resolve("data");
                var dst=data.resolve("mechanical-territory.edges");
                var boundary=Files.readAllLines(Path.of("mechanical-territory.edges"));
                if(boundary.size()!=88||Files.exists(dst))throw new IllegalStateException("independent territory file is not the reviewed envelope");
                Files.writeString(DONE,"VERIFIED mechanical closed wall envelope 1,344 blocks including existing east gate; "+count+" additional columns, "+built+
                  " new Deco blocks; "+testedWaterArches+" water-span columns kept above water. Territory: 88 separate 16-block edges (1,408 blocks).\n",StandardOpenOption.CREATE_NEW);
                Files.copy(Path.of("mechanical-territory.edges"),dst);
                s.saveEverything(true,true,true);
                LogUtils.getLogger().info("MECH_RING SAVED and block-verified columns={} Deco={} distinct territory pieces={}",count,built,boundary.size());
                phase=3;
            }
            if(phase==3){
                viewer=s.getPlayerList().getPlayers().getFirst();
                if(viewer.isPassenger())viewer.stopRiding();
                old=viewer.position();oldYaw=viewer.getYRot();oldPitch=viewer.getXRot();
                oldDay=w.getDayTime();oldGame=w.getGameTime();
                var v=viewer.getAbilities();flying=v.flying;mayfly=v.mayfly;invulnerable=v.invulnerable;
                v.flying=true;v.mayfly=true;v.invulnerable=true;viewer.onUpdateAbilities();
                w.setDayTime(4500);
                // Elevated diagonally so the earlier foreground trees cannot hide the silhouette.
                viewer.connection.teleport(-8550.5,402.0,12775.5,135,35);
                camera=true;phase=4;
            }
        }catch(Exception ex){
            if(pin!=null){
                for(int i=apply-1;i>=0;i--){var q=edits.get(i);if(same(w.getBlockState(q.p),q.next))w.setBlock(q.p,q.old,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
                unpin(w);
            }
            phase=5;
            try{Files.writeString(DONE,"STOPPED after "+count+" columns and "+built+" blocks: "+ex+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception ignored){}
            LogUtils.getLogger().error("MECH_RING stopped after {} verified columns",count,ex);
        }
    }
    private static void unpin(ServerLevel w){
        if(pin!=null)w.getChunkSource().removeRegionTicket(TICKET,pin,2,pin);
        pin=null;
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class View {
        private static int frames;
        @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){
            if(!camera||Files.exists(READY))return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            boolean ok=mc.screen==null&&mc.player!=null&&Math.abs(mc.player.getX()+8550.5)<2&&mc.levelRenderer.countRenderedSections()>=100;
            frames=ok?frames+1:0;
            if(frames==120)try{Files.writeString(READY,"camera settled\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
        }
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent e){
        var w=e.getServer().overworld();unpin(w);
        if(viewer==null||old==null)return;
        var a=viewer.getAbilities();a.mayfly=mayfly;a.flying=flying;a.invulnerable=invulnerable;viewer.onUpdateAbilities();
        viewer.connection.teleport(old.x,old.y,old.z,oldYaw,oldPitch);
        w.setDayTime(oldDay+Math.max(0,w.getGameTime()-oldGame));
    }
}
