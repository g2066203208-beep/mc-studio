package dev.realwalkers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Shared destinations and authoritative presence checks for the six-rank floor and 320 audience places. */
final class DivineGalleryAttendance {
    static final int RANK_CAPACITY=DivineGallery.FIRST_AUDIENCE_RANK-1+DivineGallery.CAPACITY;
    private DivineGalleryAttendance(){}
    static BlockPos destination(BlockPos hall,int office){
        if(hall==null)return null;
        if(DivineGallery.isSpeakerOffice(office))return DivineGallery.mainSeat(hall,office);
        int index=DivineGallery.geometrySlot(office+1);
        return index<0?null:DivineGallery.seat(hall,index);
    }
    static BlockPos focus(BlockPos hall,int office){
        if(hall==null)return null;
        if(DivineGallery.isSpeakerOffice(office))return DivineCloudHall.focus(hall,office);
        int index=DivineGallery.geometrySlot(office+1);
        return index<0?null:DivineGallery.focus(hall,index);
    }
    static boolean physicallyHere(ServerLevel heaven,BlockPos hall,DivineMeeting.Seat seat){
        var foot=destination(hall,seat.office());
        var actor=heaven.getEntity(seat.proxy().id());
        if(foot==null||actor==null||!actor.isAlive()||!DivineMeeting.councilPassenger(actor)||
            actor.blockPosition().distSqr(foot)>3)return false;
        return seat.proxy().player()?actor instanceof ServerPlayer:actor instanceof Walker;
    }
    static boolean available(ServerLevel heaven,BlockPos hall,DivineMeeting.Seat seat,Entity actor){
        var foot=destination(hall,seat.office());
        return foot!=null&&DivineMeeting.standing(heaven,foot)&&
            DivineMeeting.unobstructed(heaven,actor,Vec3.atBottomCenterOf(foot));
    }
    static boolean mount(ServerLevel heaven,BlockPos hall,DivineMeeting.Seat seat,Entity actor){
        var foot=destination(hall,seat.office());var look=focus(hall,seat.office());
        return foot!=null&&look!=null&&DivineMeeting.sit(heaven,look,actor,Vec3.atBottomCenterOf(foot));
    }
}
