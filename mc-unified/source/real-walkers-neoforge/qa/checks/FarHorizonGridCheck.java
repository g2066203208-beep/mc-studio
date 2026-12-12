import dev.realwalkers.worldgen.FarHorizonGrid;

/** Deterministic footprint, alignment, overlap and failure guard. */
public final class FarHorizonGridCheck {
    private static FarHorizonGrid.Sample terrain(int x,int z) {
        var h=(float)(65+120*Math.sin(x*.01)*Math.cos(z*.005));
        return new FarHorizonGrid.Sample(Math.max(64,h),h,0x638459);
    }
    public static void main(String[] args){
        var a=FarHorizonGrid.build(new FarHorizonGrid.Key(-7936,-2432),FarHorizonGridCheck::terrain);
        var sampled=new int[1];
        var b=FarHorizonGrid.build(new FarHorizonGrid.Key(-8064,-2432),a,(x,z)->{sampled[0]++;return terrain(x,z);});
        if(sampled[0]!=65)throw new AssertionError("overlap was regenerated");
        int side=FarHorizonGrid.side(), same=0;
        if(side!=65||a.worldX(side-1)-a.worldX(0)!=8192||a.worldZ(side-1)-a.worldZ(0)!=8192)
            throw new AssertionError("footprint");
        for(int z=0;z<side;z++) for(int x=0;x<side-1;x++){
            if(a.worldX(x)!=b.worldX(x+1)||!a.point(x,z).equals(b.point(x+1,z)))
                throw new AssertionError("grid moved");
            same++;
        }
        int hole=0;
        for(int z=0;z<side-1;z++)for(int x=0;x<side-1;x++)
            if(FarHorizonGrid.innerCell(a.worldX(x)-a.key().x(),a.worldZ(z)-a.key().z()))hole++;
        if(hole!=36)throw new AssertionError("overlap with reserved center");
        try{
            FarHorizonGrid.build(a.key(),(x,z)->new FarHorizonGrid.Sample(10,20,0));
            throw new AssertionError("accepted bad sample");
        }catch(IllegalArgumentException expected){}
        Thread.currentThread().interrupt();
        try{
            FarHorizonGrid.build(a.key(),FarHorizonGridCheck::terrain);
            throw new AssertionError("cancellation published terrain");
        } catch(java.util.concurrent.CancellationException expected) {
            Thread.interrupted();
        }
        System.out.printf("65x65 samples, 256-chunk axis reach, %d identical shared samples, %d inner cells excluded%n",same,hole);
    }
}
