package dev.realwalkers.work;

import java.util.Arrays;

public final class WorkInventoryCheck {
    public static void main(String[] args) {
        check(InventoryTransferPlan.allocate(12,5,new int[]{64,2,-1,64},
              new boolean[]{true,false,false,true}), 3,2,0,0);
        check(InventoryTransferPlan.allocate(3,99,new int[]{1,2,64},
              new boolean[]{false,false,true}), 1,2,0);
        check(InventoryTransferPlan.allocate(12,5,new int[]{0,-1},
              new boolean[]{false,false}), 0,0);
        check(InventoryTransferPlan.allocate(4,-1,new int[]{64},
              new boolean[]{true}), 0);
        System.out.println("Inventory planner: existing stack first, count conservation, full/incompatible slot and invalid request passed");
    }
    private static void check(int[] actual,int... expected) {
        if(!Arrays.equals(actual,expected))throw new AssertionError(Arrays.toString(actual));
    }
}
