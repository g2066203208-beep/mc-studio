package dev.realwalkers.work;

/** Pure server-side count planning. A negative capacity means an incompatible slot. */
final class InventoryTransferPlan {
    private InventoryTransferPlan() {}
    static int[] allocate(int available, int wanted, int[] capacities, boolean[] empty) {
        if (capacities.length != empty.length) throw new IllegalArgumentException("slot count mismatch");
        int left = Math.max(0, Math.min(available, wanted));
        int[] additions = new int[capacities.length];
        for(int pass=0;pass<2&&left>0;pass++){
            for(int i=0;i<capacities.length&&left>0;i++){
                if (empty[i] != (pass==1) || capacities[i]<=0) continue;
                additions[i]=Math.min(left,capacities[i]);
                left-=additions[i];
            }
        }
        return additions;
    }
}
