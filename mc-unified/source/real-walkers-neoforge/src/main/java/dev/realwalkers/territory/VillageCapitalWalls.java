package dev.realwalkers.territory;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A reusable, bounded capital wall blueprint for the authorized village capital. */
@EventBusSubscriber(modid="realwalkers")
public final class VillageCapitalWalls {
    private static final String CAPITAL="realm_001";
    private static final int INSET=18, WALL_HEIGHT=13, TOWER_HEIGHT=22, GATE_HEIGHT=27, GATE_HALF=7;
    private static final TicketType<Long> TICKET=TicketType.create("godone_village_wall",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new WeakHashMap<>();
    private VillageCapitalWalls(){}
    record P(int x,int z){}
    record Line(P a,P b){
        boolean alongX(){return a.z==b.z;}
        int length(){return Math.abs(a.x-b.x)+Math.abs(a.z-b.z);}
        P at(int t){return new P(a.x+Integer.signum(b.x-a.x)*t,a.z+Integer.signum(b.z-a.z)*t);}
        P offset(P p,int cross){return alongX()?new P(p.x,p.z+cross):new P(p.x+cross,p.z);}
        int parameter(double x,double z){return (int)Math.round(alongX()?Math.abs(x-a.x):Math.abs(z-a.z));}
        double distance(double x,double z){return Math.hypot(x-Math.clamp(x,Math.min(a.x,b.x),Math.max(a.x,b.x)),z-Math.clamp(z,Math.min(a.z,b.z),Math.max(a.z,b.z)));}
    }
    public record Gate(int x,int z,boolean alongX){}
    public record Blueprint(Map<BlockPos,BlockState> blocks,List<Gate> gates,int streetCells,int core){}
    public static Blueprint plan(TerritoryHundredPlan.Claim city,List<TerritoryHundredPlan.Claim> claims,FactionRoadGraph roads,CapitalWard.Volume ward,long worldSeed){
        return plan(city,claims,roads,ward,worldSeed,l->true);
    }
    static Blueprint plan(TerritoryHundredPlan.Claim city,List<TerritoryHundredPlan.Claim> claims,FactionRoadGraph roads,CapitalWard.Volume ward,long worldSeed,java.util.function.Predicate<FactionRoadGraph.Link> usableRoad){

        var style=new SplittableRandom(worldSeed^(long)city.id().hashCode()*0x9e3779b97f4a7c15L);
        int bite=Math.clamp(Math.min(city.width(),city.depth())/2+style.nextInt(1,5),12,16);
        int west=city.minX()*16+INSET,east=(city.maxX()+1)*16-1-INSET;
        int north=city.minZ()*16+INSET,south=(city.maxZ()+1)*16-1-INSET;
        var vertices=List.of(new P(west+30,north),new P(east-33,north),new P(east-33,north+bite),
            new P(east-15,north+bite),new P(east-15,north+2*bite),new P(east,north+2*bite),
            new P(east,south-2*bite),new P(east-14,south-2*bite),new P(east-14,south-bite),
            new P(east-29,south-bite),new P(east-29,south),
            new P(west+36,south),new P(west+36,south-14),new P(west+17,south-14),
            new P(west+17,south-32),new P(west,south-32),
            new P(west,north+32),new P(west+14,north+32),new P(west+14,north+16),
            new P(west+30,north+16));
        var lines=new ArrayList<Line>();
        for(int i=0;i<vertices.size();i++)lines.add(new Line(vertices.get(i),vertices.get((i+1)%vertices.size())));
        var portals=new LinkedHashMap<Line,List<Integer>>();
        var openings=new HashSet<P>();
        for(var link:roads.links()){
            if(!usableRoad.test(link)||!link.from().equals(city.id())&&!link.to().equals(city.id()))continue;
            var marks=FactionRoadAlignment.sample(link,claims);
            for(var mark:marks){
                for(var line:lines){
                    var u=line.parameter(mark.x(),mark.z());
                    if(line.distance(mark.x(),mark.z())>.52||u<16||u>line.length()-16)continue;
                    var list=portals.computeIfAbsent(line,k->new ArrayList<>());
                    if(list.stream().noneMatch(t->Math.abs(t-u)<26))list.add(u);
                }
                if(mark.x()<west-12||mark.x()>east+12||mark.z()<north-12||mark.z()>south+12)continue;
                for(int x=(int)Math.floor(mark.x()-7);x<=mark.x()+7;x++)
                    for(int z=(int)Math.floor(mark.z()-7);z<=mark.z()+7;z++)
                        if(Math.hypot(x-mark.x(),z-mark.z())<6.8)openings.add(new P(x,z));
            }
        }
        if(portals.isEmpty())throw new IllegalStateException("No existing trade road intersects the inner wall");
        var blocks=new HashMap<BlockPos,BlockState>();
        var gates=new ArrayList<Gate>();
        for(var line:lines){
            var entries=portals.getOrDefault(line,List.of());
            for(int t=0;t<=line.length();t++){
                var p=line.at(t);
                for(int k=-2;k<=2;k++){
                    var q=line.offset(p,k);
                    for(int h=0;h<=WALL_HEIGHT;h++){
                        if(h==WALL_HEIGHT&&Math.abs(k)!=2)continue;
                        if(h==WALL_HEIGHT&&t%4>=2)continue;
                        wall(blocks,q,h,stone(q,h,k));
                    }
                    if(Math.abs(k)==2)wall(blocks,q,10,Blocks.POLISHED_ANDESITE.defaultBlockState());
                }
                if(t%15==7)for(int k:new int[]{-3,3})for(int h=0;h<=9;h++)
                    wall(blocks,line.offset(p,k),h,stone(p,h,k));
            }
            int spacing=Math.clamp((int)Math.round(Math.sqrt(city.size())*1.8)+style.nextInt(-5,6),35,50);
            if(line.length()>60)for(int t=29+style.nextInt(0,10);t<line.length()-24;t+=spacing){
                final int at=t;
                if(entries.stream().noneMatch(u->Math.abs(u-at)<24))tower(blocks,line.at(t),5,TOWER_HEIGHT);
            }
            for(int t:entries){
                var p=line.at(t);gates.add(new Gate(p.x,p.z,line.alongX()));
                tower(blocks,line.at(t-12),5,GATE_HEIGHT);
                tower(blocks,line.at(t+12),5,GATE_HEIGHT);
                for(int a=-11;a<=11;a++)for(int k=-3;k<=3;k++)for(int h=0;h<=20;h++){
                    int clearance=Math.abs(a)<=5?10:Math.abs(a)<=GATE_HALF?8:-1;
                    if(h<=clearance)continue;
                    if(h==20&&(Math.abs(k)<3||Math.floorMod(a,4)>=2))continue;
                    var q=line.offset(line.at(t+a),k);
                    wall(blocks,q,h,h==clearance+1||h==17?Blocks.SMOOTH_STONE.defaultBlockState():stone(q,h,k));
                }
                for(int a:new int[]{-9,9})for(int k:new int[]{-4,4})
                    wall(blocks,line.offset(line.at(t+a),k),8,Blocks.SEA_LANTERN.defaultBlockState());
            }
        }
        // Keep road floors unchanged, plus a clear path even where a smaller road intersects a return.
        blocks.keySet().removeIf(p->p.getY()<=72&&openings.contains(new P(p.getX(),p.getZ())));
        var moved=new HashMap<BlockPos,BlockState>();
        for(var item:blocks.entrySet()){
            var p=item.getKey().above(ward.core()-65);
            if(!ward.contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))
                throw new IllegalStateException("Capital wall exceeds its outer ward");
            moved.put(p,item.getValue());
        }
        // The existing trade alignment leads to the civic hub. Lay only new
        // inner-city paving, never outside the curtain or over completed trade road.
        int hubX=city.centerX(),hubZ=city.centerZ(),floor=ward.core()-1,streetCells=0;
        int plaza=Math.clamp((int)Math.round(Math.sqrt(city.size())*.95)+style.nextInt(-2,3),16,26);
        for(int x=west+6;x<=east-6;x++)for(int z=north+6;z<=south-6;z++){
            int dx=Math.abs(x-hubX),dz=Math.abs(z-hubZ);
            boolean market=dx<=plaza&&dz<=plaza;
            boolean trade=openings.contains(new P(x,z));
            boolean civic=(dx<=4&&dz<=plaza*3)||(dz<=4&&dx<=plaza*3);
            if(!market&&!trade&&!civic)continue;
            var p=new BlockPos(x,floor,z);
            if(!ward.contains(x+.5,floor+.5,z+.5)||moved.containsKey(p.above()))continue;
            if(market&&dx<plaza&&dz<plaza){
                var stone=Math.floorMod(x+z,7)==0?Blocks.POLISHED_ANDESITE:Blocks.SMOOTH_STONE;
                moved.put(p,stone.defaultBlockState());
            }else{
                moved.put(p,Blocks.STONE_BRICKS.defaultBlockState());
            }
            streetCells++;
        }
        return new Blueprint(Map.copyOf(moved),List.copyOf(gates),streetCells,ward.core());
    }
    private static void tower(Map<BlockPos,BlockState> b,P p,int r,int height){
        for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.abs(x)==r&&Math.abs(z)==r)continue;
            boolean perimeter=Math.max(Math.abs(x),Math.abs(z))==r;
            var q=new P(p.x+x,p.z+z);
            for(int h=0;h<=height;h++){
                if(h==height&&(!perimeter||Math.floorMod(x+z,4)>=2))continue;
                if(h<height&&!perimeter&&h!=0&&h!=height-2&&!(h==11&&(x!=0||z!=0)))continue;
                if(perimeter&&(h==14||h==15)&&((x==0&&Math.abs(z)==r)||(z==0&&Math.abs(x)==r)))continue;
                wall(b,q,h,(h==height-3||h==height-6)?Blocks.POLISHED_ANDESITE.defaultBlockState():stone(q,h,x+z));
            }
        }
        // Interior ladder up to the roof walk, supported by the north tower wall.
        for(int h=1;h<height-2;h++)
            wall(b,new P(p.x,p.z-r+1),h,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.SOUTH));
        b.remove(new BlockPos(p.x,65+height-2,p.z-r+1));
    }
    private static void wall(Map<BlockPos,BlockState>b,P p,int h,BlockState s){
        b.put(new BlockPos(p.x,65+h,p.z),s);
    }
    private static BlockState stone(P p,int h,int k){
        if(h<2)return Blocks.POLISHED_ANDESITE.defaultBlockState();
        int v=Math.floorMod((p.x*73^p.z*131^h*59),31);
        if(v==0)return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        if(v<3&&h<5)return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        return Blocks.STONE_BRICKS.defaultBlockState();
    }

    /** Upgrade only the current capital's established trade carriageway, and one approach chunk. */
    public static int paveStone(MinecraftServer server){
        if(JOBS.containsKey(server))return 0;
        var l=server.overworld();
        if(!(l.getChunkSource().getGenerator() instanceof FlatLevelSource)||
           !"Godone 超平坦".equals(server.getWorldData().getLevelName()))return 0;
        var claims=TerritoryHundredRuntime.claims(server);
        var graph=TerritoryHundredRuntime.roadNetwork(server).orElse(null);
        var ward=CapitalWard.active(l);
        if(claims.isEmpty()||graph==null||ward==null)return 0;
        var blocks=new HashMap<BlockPos,BlockState>();
        int extension=16,half=FactionRoadGraph.HALF_WIDTH;
        for(var link:graph.links()){
            if(!link.from().equals(CAPITAL)&&!link.to().equals(CAPITAL))continue;
            for(var mark:FactionRoadAlignment.sample(link,claims)){
                if(mark.x()<ward.x0()-extension-half||mark.x()>=ward.x1()+extension+half||
                   mark.z()<ward.z0()-extension-half||mark.z()>=ward.z1()+extension+half)continue;
                for(int x=(int)Math.floor(mark.x()-half);x<=mark.x()+half;x++)
                    for(int z=(int)Math.floor(mark.z()-half);z<=mark.z()+half;z++){
                        if(x<ward.x0()-extension||x>=ward.x1()+extension||
                           z<ward.z0()-extension||z>=ward.z1()+extension||
                           Math.hypot(x-mark.x(),z-mark.z())>half+.12)continue;
                        blocks.put(new BlockPos(x,ward.core()-1,z),Blocks.STONE_BRICKS.defaultBlockState());
                    }
            }
        }
        if(blocks.isEmpty())return 0;
        JOBS.put(server,new Job(l,new Blueprint(Map.copyOf(blocks),List.of(),blocks.size(),ward.core()),true));
        LogUtils.getLogger().info("GODONE_CAPITAL_STONE_PLAN roadCells={} outsideLimit={}",blocks.size(),extension);
        return blocks.size();
    }
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godonecapital").requires(s->s.hasPermission(2))
            .then(Commands.literal("walls").then(Commands.literal("build").executes(c->{
                int n=start(c.getSource().getServer());
                if(n<=0)c.getSource().sendFailure(Component.literal("未开始：须在原超平坦存档，并已载入领地和商路。"));
                else c.getSource().sendSuccess(()->Component.literal("村民主城城墙开始分批施工：规划 "+n+" 格，已有方块不覆盖。"),true);
                return Math.max(0,n);
            })))
            .then(Commands.literal("roads").then(Commands.literal("stone").executes(c->{
                int n=paveStone(c.getSource().getServer());
                if(n>0)c.getSource().sendSuccess(()->Component.literal("主城石路开始施工：只更新现有商路和一段城外接驳。"),true);
                return n;
            }))));
    }
    public static int start(MinecraftServer server){
        if(JOBS.containsKey(server))return 0;
        var l=server.overworld();
        if(!(l.getChunkSource().getGenerator() instanceof FlatLevelSource)||
           !"Godone 超平坦".equals(server.getWorldData().getLevelName()))return 0;
        var claims=TerritoryHundredRuntime.claims(server);
        var outline=claims.stream().filter(c->CAPITAL.equals(c.id())).findFirst();
        var road=TerritoryHundredRuntime.roadNetwork(server);
        if(outline.isEmpty()||road.isEmpty())return 0;
        var initial=CapitalWard.active(l);
        if(initial==null)return 0;
        var b=plan(outline.get(),claims,road.get(),initial,l.getSeed());
        CapitalWard.reserveConstruction(l,initial.core(),initial.core()+GATE_HEIGHT);
        JOBS.put(server,new Job(l,b,false));
        LogUtils.getLogger().info("GODONE_CAPITAL_WALL_PLAN blocks={} gates={} outerChunks={} streetCells={}",
            b.blocks.size(),b.gates,outline.get().size(),b.streetCells);
        return b.blocks.size();
    }
    /** Common curtain builder for explicitly assigned claims; does not register a magic ward or a fictional exterior road. */
    public static int startAssigned(MinecraftServer server,CityProfileBinding binding,
                           java.util.function.Predicate<FactionRoadGraph.Link> verifiedRoad,
                           java.util.function.UnaryOperator<BlockState> material){
        if(JOBS.containsKey(server))return 0;
        var l=server.overworld();
        if(!server.isSameThread()||!(l.getChunkSource().getGenerator() instanceof FlatLevelSource)||
            !"Godone 超平坦".equals(server.getWorldData().getLevelName())||CAPITAL.equals(binding.claimId()))return 0;
        var claims=TerritoryHundredRuntime.claims(server);var roads=TerritoryHundredRuntime.roadNetwork(server);
        var c=claims.stream().filter(k->k.id().equals(binding.claimId())).findFirst().orElse(null);
        if(c==null||roads.isEmpty())return 0;
        int core=l.getChunkSource().getGenerator().getBaseHeight(c.centerX(),c.centerZ(),
            net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,l,l.getChunkSource().randomState());
        var bounds=CapitalWard.calculate(c,core,core-1,core+GATE_HEIGHT,l.getMinBuildHeight(),l.getMaxBuildHeight());
        var raw=plan(c,claims,roads.get(),bounds,l.getSeed(),verifiedRoad);
        var blocks=new HashMap<BlockPos,BlockState>();
        for(var e:raw.blocks.entrySet())if(e.getKey().getY()>=core)blocks.put(e.getKey(),Objects.requireNonNull(material.apply(e.getValue())));
        // Wall-only step. Interior paving, housing and stations require their own native survey.
        var b=new Blueprint(Map.copyOf(blocks),raw.gates,0,core);
        JOBS.put(server,new Job(l,b,false,binding.claimId()+"/"+binding.profile().id()));
        LogUtils.getLogger().info("GODONE_ASSIGNED_WALL_PLAN claim={} profile={} blocks={} gates={}",binding.claimId(),binding.profile().id(),b.blocks.size(),b.gates);
        return b.blocks.size();
    }
    public static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var job=JOBS.get(s);if(job==null)return;
        if(job.tick()){
            JOBS.remove(s);
            s.saveEverything(true,false,true);
            LogUtils.getLogger().info("{} placed={} already={} existingPaving={} blocked={} claimProfile={}",job.upgrade?"GODONE_CAPITAL_STONE_SAVED":"GODONE_CAPITAL_WALL_SAVED",job.placed,job.already,job.existingPaving,job.blocked,job.label);
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        var job=JOBS.remove(e.getServer());if(job!=null)job.release();
    }
    private static final class Job {
        final ServerLevel level;
        final Map<Long,List<Map.Entry<BlockPos,BlockState>>> groups=new TreeMap<>();
        final ArrayDeque<Long> queue;
        final int core; final boolean upgrade;final String label;
        long pending;int index,placed,already,blocked,existingPaving;boolean held;
        Job(ServerLevel level,Blueprint b,boolean upgrade){this(level,b,upgrade,"legacy-village");}
        Job(ServerLevel level,Blueprint b,boolean upgrade,String label){
            this.level=level;this.core=b.core;this.upgrade=upgrade;this.label=label;
            b.blocks.forEach((p,s)->groups.computeIfAbsent(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4),k->new ArrayList<>()).add(Map.entry(p,s)));
            groups.values().forEach(v->v.sort(Comparator.comparingInt(a->a.getKey().getY())));
            queue=new ArrayDeque<>(groups.keySet());
        }
        boolean tick(){
            int budget=1700;
            while(budget>0){
                if(!held){
                    if(queue.isEmpty())return true;
                    pending=queue.removeFirst();held=true;index=0;
                    level.getChunkSource().addRegionTicket(TICKET,new ChunkPos(pending),0,pending);
                }
                var chunk=new ChunkPos(pending);
                if(level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null)return false;
                var list=groups.get(pending);
                while(index<list.size()&&budget-->0){
                    var write=list.get(index++);var p=write.getKey();var state=write.getValue();
                    var old=level.getBlockState(p);
                    if(old.equals(state)){already++;continue;}
                    if(p.getY()<core){
                        if(!old.is(Blocks.GRASS_BLOCK)&&!(upgrade&&(
                            old.is(Blocks.DIRT_PATH)||old.is(Blocks.DIRT)||old.is(Blocks.PACKED_MUD)||
                            old.is(Blocks.COARSE_DIRT)||old.is(Blocks.ROOTED_DIRT)))){existingPaving++;continue;}
                        if(!level.isEmptyBlock(p.above())||!level.isEmptyBlock(p.above(2))){blocked++;continue;}
                    }else if(!old.isAir()||level.getBlockEntity(p)!=null){blocked++;continue;}
                    if(level.setBlock(p,state,2))placed++;else blocked++;
                }
                if(index>=list.size()){release();groups.remove(pending);}
            }
            return false;
        }
        void release(){
            if(held){level.getChunkSource().removeRegionTicket(TICKET,new ChunkPos(pending),0,pending);held=false;}
        }
    }
}
