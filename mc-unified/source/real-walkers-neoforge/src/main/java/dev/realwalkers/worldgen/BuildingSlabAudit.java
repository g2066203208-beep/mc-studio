package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** A slab owns one block position, but spans only half its height unless doubled.
 *  Audit actual collision faces; don't guess a building's intent or mutate existing saves. */
@EventBusSubscriber(modid="realwalkers")
public final class BuildingSlabAudit {
    private static final double EPS=1e-6;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private BuildingSlabAudit(){}
    enum Notice {
        FLOATING("六面无接触"), FIXTURE_GAP("上方摆件悬空半格"), SEAM("相邻半砖接缝错层，需核对设计")
        ;
        final String label; Notice(String label){this.label=label;}
    }
    private static boolean reaches(AABB b,Direction face){
        return switch(face){
            case DOWN->b.minY<=EPS;case UP->b.maxY>=1-EPS;
            case NORTH->b.minZ<=EPS;case SOUTH->b.maxZ>=1-EPS;
            case WEST->b.minX<=EPS;case EAST->b.maxX>=1-EPS;
        };
    }
    private static boolean overlap(double a,double b,double c,double d){
        return Math.min(b,d)-Math.max(a,c)>EPS;
    }
    static boolean contact(List<AABB> aa,List<AABB> bb,Direction d){
        for(var a:aa)for(var b:bb){
            if(!reaches(a,d)||!reaches(b,d.getOpposite()))continue;
            boolean x=d.getAxis()==Direction.Axis.X||overlap(a.minX,a.maxX,b.minX,b.maxX);
            boolean y=d.getAxis()==Direction.Axis.Y||overlap(a.minY,a.maxY,b.minY,b.maxY);
            boolean z=d.getAxis()==Direction.Axis.Z||overlap(a.minZ,a.maxZ,b.minZ,b.maxZ);
            if(x&&y&&z)return true;
        }
        return false;
    }
    static List<Notice> inspect(BlockGetter l,BlockPos p){
        var s=l.getBlockState(p);
        if(!(s.getBlock() instanceof SlabBlock))return List.of();
        var result=new ArrayList<Notice>(3);
        var boxes=s.getCollisionShape(l,p).toAabbs();
        boolean anchor=false,seam=false;
        for(var d:Direction.values()){
            var q=p.relative(d);var n=l.getBlockState(q);
            boolean touching=contact(boxes,n.getCollisionShape(l,q).toAabbs(),d);
            anchor|=touching;
            // Top and bottom slabs at the same grid height only meet on a mathematical line,
            // not on a face. Report as review, never autofill intentional steps or openings.
            if(d.getAxis().isHorizontal()&&!touching&&n.getBlock() instanceof SlabBlock
                &&n.getValue(SlabBlock.TYPE)!=s.getValue(SlabBlock.TYPE))seam=true;
        }
        var above=l.getBlockState(p.above());
        if(s.getValue(SlabBlock.TYPE)==SlabType.BOTTOM&&(above.getBlock() instanceof FlowerPotBlock
            ||above.getBlock() instanceof LanternBlock&&!above.getValue(LanternBlock.HANGING)))result.add(Notice.FIXTURE_GAP);
        if(!anchor)result.add(Notice.FLOATING);
        if(seam)result.add(Notice.SEAM);
        return List.copyOf(result);
    }
    /** Called after building placement. Border cells are left to the loaded-level scan,
     * because neighboring sections may not yet have their buildings. */
    static void generated(ChunkAccess c){
        var cp=c.getPos();var sections=c.getSections();var p=new BlockPos.MutableBlockPos();
        int floating=0,fixtures=0,seams=0;var examples=new ArrayList<String>(4);
        for(int i=0;i<sections.length;i++){
            if(!sections[i].maybeHas(s->s.getBlock() instanceof SlabBlock))continue;
            int y0=c.getSectionYFromSectionIndex(i)*16;
            for(int y=0;y<16;y++)for(int x=1;x<15;x++)for(int z=1;z<15;z++){
                if(!(sections[i].getBlockState(x,y,z).getBlock() instanceof SlabBlock))continue;
                p.set(cp.getMinBlockX()+x,y0+y,cp.getMinBlockZ()+z);
                for(var n:inspect(c,p)){
                    switch(n){case FIXTURE_GAP->fixtures++;case FLOATING->floating++;case SEAM->seams++;}
                    if(n!=Notice.SEAM&&examples.size()<4)examples.add(p.toShortString()+": "+n.label);
                }
            }
        }
        if(floating+fixtures>0)LOG.warn("GODONE_SLAB_GENERATION chunk={} floating={} fixtureGaps={} reviewSeams={} examples={}",
            cp,floating,fixtures,seams,examples);
        else if(seams>0)LOG.debug("GODONE_SLAB_GENERATION chunk={} reviewSeams={}",cp,seams);
    }
    @SubscribeEvent static void register(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_audit_slabs").requires(s->s.hasPermission(2))
            .executes(c->scan(c.getSource(),12))
            .then(Commands.argument("radius",IntegerArgumentType.integer(2,16))
            .executes(c->scan(c.getSource(),IntegerArgumentType.getInteger(c,"radius")))));
    }
    private static boolean loadedNeighbors(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.hasChunkAt(p.east())&&l.hasChunkAt(p.west())&&l.hasChunkAt(p.north())&&l.hasChunkAt(p.south());
    }
    private static int scan(net.minecraft.commands.CommandSourceStack src,int radius){
        var l=src.getLevel();var center=BlockPos.containing(src.getPosition());int slabs=0,high=0,review=0,skipped=0;
        var notes=new ArrayList<String>();
        for(var mutable:BlockPos.betweenClosed(center.offset(-radius,-12,-radius),center.offset(radius,12,radius))){
            if(l.isOutsideBuildHeight(mutable))continue;
            if(!loadedNeighbors(l,mutable)){skipped++;continue;}
            if(!(l.getBlockState(mutable).getBlock() instanceof SlabBlock))continue;
            slabs++;
            for(var issue:inspect(l,mutable)){
                if(issue==Notice.SEAM)review++;else high++;
                if(notes.size()<10)notes.add(mutable.toShortString()+"  "+issue.label);
            }
        }
        var headline="半砖 "+slabs+" 块｜明显问题 "+high+" 处｜待核接缝 "+review+" 处"
            +(skipped==0?"":"｜未加载坐标 "+skipped);
        src.sendSuccess(()->Component.literal(headline),false);
        for(var note:notes)src.sendSuccess(()->Component.literal(note),false);
        return slabs;
    }
}
