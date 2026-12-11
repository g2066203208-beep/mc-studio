package dev.cloudwindow;

public final class RenderHandoffVerticalCheck {
    public static void main(String[] args){
        expect(true,4,63,224,224);
        expect(true,10,63,319,325);
        expect(false,4,63,224,300);
        expect(false,4,63,224,Double.NaN);
        expect(false,4,63,Double.POSITIVE_INFINITY,63);
        expect(true,4,63,120,130);
        expect(true,2,319,319,326);
        expect(false,2,63,224,224);
        System.out.println("Wide sky arrivals use their authoritative eye, while narrow gates retain their mapped bounds.");
    }
    private static void expect(boolean expected,int width,int terrain,double player,double camera){
        if(RenderHandoffLease.cameraWithinVerticalWindow(width,terrain,player,camera)!=expected)
            throw new AssertionError("width="+width+" terrain="+terrain+" player="+player+" camera="+camera);
    }
}
