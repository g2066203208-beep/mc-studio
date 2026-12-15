package dev.realwalkers.city;
/** Pure geometry used by the native horse navigation provider. */
public final class FlatHorseLane{
    private FlatHorseLane(){}
    public static int parkingX(int z,int direction){return x(z,direction)+3*direction;}
    public static int x(int z,int direction){
        if(direction!=-1&&direction!=1)throw new IllegalArgumentException("Must select a travel heading");
        return FlatTradeRoadGeometry.centerX(z)+(direction>0?1:-1);
    }
}
