package dev.cloudwindow;

public final class ShipPortalRenderLeaseCheck {
    public static void main(String[] args){
        int[] opens={0},closes={0};
        var uploads=new ShipPortalRenderLease<String,Object>(
            key->{opens[0]++;return new Object();},held->closes[0]++);
        uploads.nextFrame();
        if(opens[0]!=0)throw new AssertionError("offscreen allocated");
        for(int frame=0;frame<120;frame++){
            uploads.nextFrame();
            if(uploads.use("ship at open pane")!=uploads.use("ship at open pane"))
                throw new AssertionError("two halves opened separate uploads");
        }
        if(opens[0]!=1||closes[0]!=0)throw new AssertionError("new buffers per frame");
        uploads.nextFrame();
        uploads.nextFrame();
        uploads.nextFrame();
        if(closes[0]!=1)throw new AssertionError("left-behind buffer");
        uploads.use("old world");
        uploads.use("new world");
        if(opens[0]!=3||closes[0]!=2)throw new AssertionError("key change did not dispose");
        uploads.clear();
        uploads.clear();
        if(closes[0]!=3)throw new AssertionError("disposal not idempotent");
        System.out.println("ShipPortalRenderLeaseCheck: 240 half-draw requests use one session; idle, level change and exit release.");
    }
}
