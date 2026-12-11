package dev.cloudwindow;

public final class RenderHandoffVerticalCheck {
    public static void main(String[] args){
        if(!RenderHandoffLease.thirdPersonMayRender(4,true,true,23*23)||
            RenderHandoffLease.thirdPersonMayRender(2,true,true,23*23)||
            RenderHandoffLease.thirdPersonMayRender(4,false,true,23*23)||
            RenderHandoffLease.thirdPersonMayRender(4,true,false,23*23)||
            RenderHandoffLease.thirdPersonMayRender(4,true,true,26.01*26.01)||
            RenderHandoffLease.thirdPersonMayRender(4,true,true,Double.NaN))
            throw new AssertionError("third-person coverage guard");
        if(!RenderHandoffLease.sameSurveyCenter(-5,-5,10,-2,-2,4)||
           !RenderHandoffLease.sameSurveyCenter(35,10,10,38,13,4)||
            RenderHandoffLease.sameSurveyCenter(-5,-5,10,-1,-2,4)||
            RenderHandoffLease.sameSurveyCenter(-5,-5,10,-5,-5,4)||
            RenderHandoffLease.sameSurveyCenter(-2,-2,4,-2,-2,4))
            throw new AssertionError("survey must share the portal center, not its minimum corner");
        for(int x=-5;x<5;x++)for(int z=-5;z<5;z++)
            if(RenderHandoffLease.outsideCore(-2,-2,4,x,z)!=!(x>=-2&&x<2&&z>=-2&&z<2))
                throw new AssertionError("near/far overlap: "+x+","+z);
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
