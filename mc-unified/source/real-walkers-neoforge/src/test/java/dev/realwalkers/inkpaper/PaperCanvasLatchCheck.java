package dev.realwalkers.inkpaper;
public final class PaperCanvasLatchCheck {
    static void require(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String... args){
        var latch=new PaperCanvasLatch();
        for(int j=0;j<3;j++){
            for(int i=0;i<9;i++)require(!latch.tick(true));
            require(!latch.tick(false));
        }
        for(int i=0;i<9;i++)require(!latch.tick(true));
        require(latch.tick(true));require(latch.tick(true));
        require(!latch.tick(false));require(!latch.tick(true));
        System.out.println("PaperCanvasLatchCheck: tap and early release never summon, ten uninterrupted ticks summon, release hides.");
    }
}
