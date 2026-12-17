package dev.realwalkers;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Actual saved faction land, not a biome approximation or a preview rectangle. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionTerritoryLocator {
    public record Entry(String faith,String title,String realm){}
    public record Report(int chunks,int edgePieces,int components,int holes){}
    public record Edge(BlockPos block,int nx,int nz){}
    public static final List<Entry> OVERWORLD=List.of(
      new Entry("villager","村民","realm_001"),new Entry("mechanical","机械","realm_002"),
      new Entry("arcane","奥术","realm_003"),new Entry("undead","亡灵","realm_004"),
      new Entry("illager","灾厄","realm_005"));
    private static final int[] DX={-1,1,0,0}, DZ={0,0,-1,1};
    private FactionTerritoryLocator(){}
    public static Optional<TerritoryHundredPlan.Claim> claim(MinecraftServer s,Entry e){
        return SettlementMap.get(s.overworld()).atlasClaims().stream().filter(c->c.id().equals(e.realm())).findFirst();
    }
    public static List<Edge> boundary(TerritoryHundredPlan.Claim c){
        var out=new ArrayList<Edge>();
        for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++)if(c.owns(x,z)){
            for(int i=0;i<4;i++)if(!c.owns(x+DX[i],z+DZ[i])){
                out.add(new Edge(new BlockPos(x*16+8+DX[i]*8,0,z*16+8+DZ[i]*8),DX[i],DZ[i]));
            }
        }
        return List.copyOf(out);
    }
    public static Edge sample(TerritoryHundredPlan.Claim c,int side){
        int i=Math.floorMod(side,4);
        return boundary(c).stream().filter(e->e.nx==DX[i]&&e.nz==DZ[i]).min(
            Comparator.comparingInt(e->Math.abs((DX[i]==0?e.block.getX():e.block.getZ())-(DX[i]==0?c.centerX():c.centerZ()))))
            .orElseThrow();
    }
    static Set<Long> flood(Set<Long> left, long first){
        var q=new ArrayDeque<Long>();var visited=new HashSet<Long>();
        left.remove(first);q.add(first);visited.add(first);
        while(!q.isEmpty()){
            var c=new ChunkPos(q.removeFirst());
            for(int i=0;i<4;i++){
                long key=ChunkPos.asLong(c.x+DX[i],c.z+DZ[i]);
                if(left.remove(key)){q.add(key);visited.add(key);}
            }
        }return visited;
    }
    public static Report report(TerritoryHundredPlan.Claim c){
        var land=new HashSet<Long>();var air=new HashSet<Long>();
        for(int x=c.minX()-1;x<=c.maxX()+1;x++)for(int z=c.minZ()-1;z<=c.maxZ()+1;z++)
          (c.owns(x,z)?land:air).add(ChunkPos.asLong(x,z));
        int size=land.size(),parts=0,holes=0;
        while(!land.isEmpty()){flood(land,land.iterator().next());parts++;}
        flood(air,ChunkPos.asLong(c.minX()-1,c.minZ()-1));
        while(!air.isEmpty()){flood(air,air.iterator().next());holes++;}
        return new Report(size,boundary(c).size(),parts,holes);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_locate")
            .then(Commands.argument("faction",StringArgumentType.word())
              .suggests((ctx,b)->SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(
                    OVERWORLD.stream().map(Entry::faith),java.util.stream.Stream.of("angel")),b))
              .executes(c->locate(c.getSource(),StringArgumentType.getString(c,"faction"),false))
              .then(Commands.literal("edge").executes(c->locate(c.getSource(),StringArgumentType.getString(c,"faction"),true)))));
    }
    private static int locate(CommandSourceStack src,String id,boolean edge){
        if(id.equals("angel")){
            var p=DivineMeeting.get(src.getServer()).hall;
            src.sendSuccess(()->Component.literal(p==null?"天使：天界议事厅尚未生成。主世界没有天使领地。":
                "天使：天界议事厅 "+p.toShortString()+"。不是主世界领地；当前没有登记成片的天界领地边界。"),false);
            return p==null?0:1;
        }
        var faction=OVERWORLD.stream().filter(q->q.faith.equals(id)).findFirst().orElse(null);
        if(faction==null){src.sendFailure(Component.literal("未知阵营。输入 /godone_locate 后用 Tab 查看。"));return 0;}
        var c=claim(src.getServer(),faction).orElse(null);
        if(c==null){src.sendFailure(Component.literal(faction.title+"阵营没有登记领地。"));return 0;}
        var check=report(c);var spot=sample(c,3).block();
        int x=edge?spot.getX():c.centerX(),z=edge?spot.getZ():c.centerZ();
        if(!edge&&!c.owns(x>>4,z>>4)){
            var closest=closestOwned(c,x,z);x=closest.getMiddleBlockX();z=closest.getMiddleBlockZ();
        }
        String loc=x+" "+z;
        var coords=Component.literal(loc).withStyle(s->s.withColor(net.minecraft.ChatFormatting.GREEN)
            .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD,loc)));
        var msg=Component.literal(faction.title+" · 主世界 "+(edge?"南侧边界":"领地内定位点")+" X/Z：")
                .append(coords).append(Component.literal(" ｜ "+check.chunks+" 区块，"+check.edgePieces+" 条区块边，"+check.components+" 片，"+check.holes+" 孔洞"));
        src.sendSuccess(()->msg,false);return 1;
    }
    private static ChunkPos closestOwned(TerritoryHundredPlan.Claim c,int x,int z){
        var wanted=new ChunkPos(x>>4,z>>4);ChunkPos closest=null;int best=Integer.MAX_VALUE;
        for(int a=c.minX();a<=c.maxX();a++)for(int b=c.minZ();b<=c.maxZ();b++)if(c.owns(a,b)){
            int d=Math.abs(a-wanted.x)+Math.abs(b-wanted.z);
            if(d<best){closest=new ChunkPos(a,b);best=d;}
        }
        return Objects.requireNonNull(closest);
    }
}
