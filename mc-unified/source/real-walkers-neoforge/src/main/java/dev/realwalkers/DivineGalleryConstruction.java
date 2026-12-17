package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;

/** Staged official chamber revision. Preflight the entire geometry before writing its own blueprint. */
final class DivineGalleryConstruction {
    enum Progress { WORKING, READY, OBSTRUCTED }
    private static final int BUDGET=2000;
    private static final int UPDATE=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final TicketType<ChunkPos> WARM=TicketType.create("godone_council_gallery",Comparator.comparingLong(ChunkPos::toLong),100);
    private final BlockPos hall;
    private final List<BlockPos> volume, obsolete, expiredPlinths;
    private int check,place,remove,icons;
    private boolean blocked;
    DivineGalleryConstruction(BlockPos hall,boolean ownsOriginalHall){this(hall,ownsOriginalHall,false);}
    DivineGalleryConstruction(BlockPos hall,boolean ownsOriginalHall,boolean ownsSixSeatHall){
        this.hall=hall.immutable();
        var build=DivineGallery.build(hall);volume=List.copyOf(build);
        var oldIcons=new LinkedHashSet<BlockPos>();
        if(ownsOriginalHall){
            for(int i=0;i<DivineCloudHall.SEATS;i++){
                var p=DivineCloudHall.iconAnchor(hall,i);
                if(p!=null)oldIcons.add(p);
            }
        }
        if(ownsSixSeatHall)for(int i:DivineGallery.oldMainSources())oldIcons.add(DivineCloudHall.iconAnchor(hall,i));
        for(int i=0;i<DivineGallery.SPEAKER_RANKS;i++)oldIcons.remove(DivineGallery.mainIcon(hall,i));
        obsolete=ownsOriginalHall?List.copyOf(DivineGallery.replacedObsoleteCloud(hall)):
            ownsSixSeatHall?List.copyOf(DivineGallery.obsoleteFurniture(hall)):List.of();
        expiredPlinths=List.copyOf(oldIcons);
    }
    BlockPos hall(){return hall;}
    static void warm(ServerLevel l,BlockPos hall){
        var chunk=new ChunkPos(hall);l.getChunkSource().addRegionTicket(WARM,chunk,4,chunk);
    }
    static boolean validate(ServerLevel l,BlockPos h){
        if(h==null||!l.hasChunkAt(h)||!l.getBlockState(h).equals(DivineMeeting.cloud()))return false;
        for(int office=0;office<DivineGallery.SPEAKER_RANKS;office++)
            if(!DivineMeeting.standing(l,DivineGalleryAttendance.destination(h,office)))return false;
        for(int side=0;side<4;side++)
            for(int i:new int[]{0,79})
                if(!DivineMeeting.standing(l,DivineGallery.seat(h,side*80+i)))return false;
        return true;
    }
    private static boolean officialIcon(ServerLevel l,BlockPos p){
        return l.getBlockEntity(p) instanceof SeatIconPlinth.Icon icon
            &&icon.saveWithoutMetadata(l.registryAccess()).getBoolean("Hall");
    }
    Progress tick(ServerLevel l){
        if(blocked)return Progress.OBSTRUCTED;
        warm(l,hall);
        int r=DivineGallery.RADIUS;
        for(int x=(hall.getX()-r)>>4;x<=((hall.getX()+r)>>4);x++)
            for(int z=(hall.getZ()-r)>>4;z<=((hall.getZ()+r)>>4);z++)
                if(!l.hasChunkAt(new BlockPos(x<<4,hall.getY(),z<<4)))return Progress.WORKING;
        // Never replace even an authored block while a real participant stands within the build bounds.
        var bounds=new AABB(hall.getX()-r,hall.getY()-4,hall.getZ()-r,
            hall.getX()+r+1,hall.getY()+DivineGallery.HEIGHT,hall.getZ()+r+1);
        if(!l.getEntities((Entity)null,bounds,e->!e.isSpectator()).isEmpty())return Progress.WORKING;
        var cloud=DivineMeeting.cloud();
        int n=BUDGET;
        while(check<volume.size()&&n-->0){
            var p=volume.get(check++);
            if(l.isOutsideBuildHeight(p)||!l.getWorldBorder().isWithinBounds(p)||
                !l.isEmptyBlock(p)&&!l.getBlockState(p).equals(cloud)&&!officialIcon(l,p)){
                blocked=true;return Progress.OBSTRUCTED;
            }
        }
        if(check<volume.size())return Progress.WORKING;
        while(place<volume.size()&&n-->0){
            var p=volume.get(place++);
            if(l.isEmptyBlock(p))l.setBlock(p,cloud,UPDATE);
            else if(!l.getBlockState(p).equals(cloud)&&!officialIcon(l,p)){
                blocked=true;return Progress.OBSTRUCTED;
            }
        }
        if(place<volume.size())return Progress.WORKING;
        while(remove<obsolete.size()&&n-->0){
            var p=obsolete.get(remove++);
            // Only remove our exact prior-plan coordinates still containing our exact native cloud.
            if(l.getBlockState(p).equals(cloud))l.setBlock(p,Blocks.AIR.defaultBlockState(),UPDATE);
        }
        if(remove<obsolete.size())return Progress.WORKING;
        while(icons<expiredPlinths.size()&&n-->0){
            var p=expiredPlinths.get(icons++);
            if(officialIcon(l,p))l.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }
        if(icons<expiredPlinths.size())return Progress.WORKING;
        if(!validate(l,hall)){blocked=true;return Progress.OBSTRUCTED;}
        return Progress.READY;
    }
}
