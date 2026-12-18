package dev.realwalkers.worldgen;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Validate the built result, not merely a sketch. Each call reads local finished columns only. */
final class InnWalkContract {
    private InnWalkContract(){}
    static void check(ChunkAccess chunk,CivicHallSite site,int floor,CityFirstGenerator.InnSite pins){
        for(int v=5;v<=21;v++)clear(chunk,at(site,16,v,floor+1),"public-aisle");
        for(int v=13;v<=20;v++)for(int u=17;u<=19;u++)clear(chunk,at(site,u,v,floor+7),"guest-hall");
        for(int u=24;u<=27;u++)clear(chunk,at(site,u,20,floor+1),"delivery-lane");
        for(var t:pins.tables()){
            clear(chunk,t.standing(),"table-approach");
            require(chunk,t.menu(),Blocks.LECTERN,"menu");
            require(chunk,t.tray(),Blocks.BARREL,"tray");
        }
        for(var b:pins.beds()){
            require(chunk,b,Blocks.RED_BED,"bed");
            if(local(chunk,b)&&chunk.getBlockEntityNbt(b)==null)fail("bed-entity",b);
        }
        require(chunk,pins.frontDesk(),Blocks.LECTERN,"reception");
        require(chunk,pins.orders(),Blocks.LECTERN,"kitchen-orders");
        require(chunk,pins.oven(),Blocks.FURNACE,"oven");
        require(chunk,pins.pantry(),Blocks.BARREL,"pantry");
    }
    private static BlockPos at(CivicHallSite site,int u,int v,int y){
        return new BlockPos(site.worldX(u,v),y,site.worldZ(u,v));
    }
    private static boolean local(ChunkAccess c,BlockPos p){
        return (p.getX()>>4)==c.getPos().x&&(p.getZ()>>4)==c.getPos().z;
    }
    private static void clear(ChunkAccess c,BlockPos p,String role){
        if(!local(c,p))return;
        for(int i=0;i<2;i++){
            var q=p.above(i);var s=c.getBlockState(q);
            if(!s.isAir()&&!s.is(BlockTags.WOODEN_DOORS)&&!s.getCollisionShape(c,q).isEmpty())fail(role,q);
        }
    }
    private static void require(ChunkAccess c,BlockPos p,net.minecraft.world.level.block.Block b,String role){
        if(local(c,p)&&!c.getBlockState(p).is(b))fail(role,p);
    }
    private static void fail(String role,BlockPos p){
        if(Boolean.getBoolean("godone.qa.strictArchitecture"))throw new IllegalStateException("inn-"+role+"@"+p.toShortString());
        LogUtils.getLogger().warn("GODONE_ARCHITECTURE_CHECK inn-{}@{}",role,p.toShortString());
    }
}
