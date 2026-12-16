package dev.realwalkers;

/** Authorization is independent of any client menu or reported item stack. */
final class LensInspectionPolicy {
    private LensInspectionPolicy() {}
    static boolean canTake(boolean spectator,boolean creative,boolean dead,boolean verifiedRagdoll,boolean freshAccess){
        return !spectator&&!creative&&freshAccess&&(dead||verifiedRagdoll);
    }
    static int acceptedCount(int alreadyPresent,int maxEach,int remaining){
        return remaining<=0||maxEach<=alreadyPresent?0:Math.min(remaining,maxEach-alreadyPresent);
    }
    static boolean allow(boolean spectator,boolean creative,boolean lens,boolean dead,boolean verifiedRagdoll,
                         double distanceSquared,boolean visible){
        return !spectator&&visible&&Double.isFinite(distanceSquared)&&distanceSquared>=0&&distanceSquared<=25
            &&(creative||lens||dead||verifiedRagdoll);
    }
}
