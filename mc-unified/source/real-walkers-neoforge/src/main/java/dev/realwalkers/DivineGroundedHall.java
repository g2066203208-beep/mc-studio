package dev.realwalkers;

import angelgate.Gate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Moves only an idle, machine-built floating hall onto Heaven's verified continuous cloud floor. */
final class DivineGroundedHall {
    private static final int R=DivineGallery.RADIUS,W=2*R+1,H=DivineGallery.HEIGHT+5,BLOCK_SCAN=16000,ERASE_BATCH=1200;
    private DivineGalleryConstruction build;
    private BlockPos target;
    private List<BlockPos> generated;
    private Set<BlockPos> inventory;
    private Set<BlockPos> iconPlaces;
    private int inspected,erased,attempt;
    private boolean disabled;
    DivineGroundedHall(DivineMeeting ignored){}
    private static boolean loaded(ServerLevel l,BlockPos c){
        for(int x=(c.getX()-R)>>4;x<=((c.getX()+R)>>4);x++)for(int z=(c.getZ()-R)>>4;z<=((c.getZ()+R)>>4);z++)
            if(!l.hasChunkAt(new BlockPos(x<<4,c.getY(),z<<4)))return false;
        return true;
    }
    private static boolean cloudFloor(ServerLevel l,BlockPos p){
        for(int x:new int[]{-32,0,32})for(int z:new int[]{-32,0,32}){
            var at=p.offset(x,0,z);
            if(!l.getBlockState(at).is(Gate.CLOUD_BLOCK.get())||!l.getBlockState(at.below()).is(Gate.CLOUD_BLOCK.get()))return false;
        }
        return true;
    }
    private static boolean official(ServerLevel l,BlockPos p){
        return l.getBlockEntity(p) instanceof SeatIconPlinth.Icon icon
            && icon.saveWithoutMetadata(l.registryAccess()).getBoolean("Hall");
    }
    private static AABB bounds(BlockPos old){
        return new AABB(old.getX()-R,old.getY()-4,old.getZ()-R,old.getX()+R+1,old.getY()+DivineGallery.HEIGHT+1,old.getZ()+R+1);
    }
    void tick(ServerLevel l,DivineMeeting d){
        if(disabled||d.due!=0||!d.returns.isEmpty())return;
        var old=d.previousFloatingHall==null?d.hall:d.previousFloatingHall;
        if(old==null)return;
        DivineGalleryConstruction.warm(l,old);
        if(!loaded(l,old))return;
        if(!l.getEntities((net.minecraft.world.entity.Entity)null,bounds(old),e->!e.isSpectator()).isEmpty())return;
        if(generated==null){
            inventory=DivineGallery.build(old);
            inventory.removeIf(p->DivineGallery.isCompactFurniture(old,p));
            inventory.addAll(DivineGallery.oldFurniture(old));
            generated=new ArrayList<>(inventory);
            iconPlaces=new HashSet<>();
            for(int i:DivineGallery.oldMainSources()){
                var p=DivineCloudHall.iconAnchor(old,i);
                if(p!=null){iconPlaces.add(p);if(!inventory.contains(p))generated.add(p);}
            }
        }
        if(inspected<W*W*H){
            var q=new BlockPos.MutableBlockPos();
            int end=Math.min(W*W*H,inspected+BLOCK_SCAN);
            while(inspected<end){
                int i=inspected++;
                q.set(old.getX()+i%W-R,old.getY()+i/(W*W)-4,old.getZ()+i/W%W-R);
                if(l.isEmptyBlock(q))continue;
                if(inventory.contains(q)&&l.getBlockState(q).is(Gate.CLOUD_BLOCK.get()))continue;
                if(iconPlaces.contains(q)&&official(l,q))continue;
                disabled=true;
                System.out.println("GODONE_DIVINE_GROUND_DEFER preserve non-generated block at "+q);
                return;
            }
            return;
        }
        if(d.previousFloatingHall==null){
            if(target==null){
                var probe=attempt==0?old.atY(Gate.HEAVEN_FLOOR):DivineMeeting.anchor(l,attempt-1);
                DivineGalleryConstruction.warm(l,probe);
                if(!loaded(l,probe))return;
                if(!cloudFloor(l,probe)){if(++attempt>24)disabled=true;return;}
                target=probe;build=new DivineGalleryConstruction(target,false);
            }
            var result=build.tick(l);
            if(result==DivineGalleryConstruction.Progress.WORKING)return;
            if(result==DivineGalleryConstruction.Progress.OBSTRUCTED){
                target=null;build=null;if(++attempt>24)disabled=true;return;
            }
            d.previousFloatingHall=old;d.hall=target;d.layoutVersion=4;d.planned=null;d.placedIconRevision=0;d.iconRevision++;d.setDirty();
            d.ensureIcons(l);
            System.out.println("GODONE_DIVINE_GROUNDED "+target+" old="+old);
        }
        int end=Math.min(generated.size(),erased+ERASE_BATCH);
        while(erased<end){
            var p=generated.get(erased++);
            var b=l.getBlockState(p);
            if(inventory.contains(p)&&b.is(Gate.CLOUD_BLOCK.get())||iconPlaces.contains(p)&&official(l,p))
                l.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        }
        if(erased==generated.size()){
            d.previousFloatingHall=null;d.setDirty();disabled=true;
            System.out.println("GODONE_DIVINE_FLOATING_SHELL_REMOVED "+old);
        }
    }
}
