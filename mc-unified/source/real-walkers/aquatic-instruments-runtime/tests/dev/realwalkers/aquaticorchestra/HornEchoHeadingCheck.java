package dev.realwalkers.aquaticorchestra;

public final class HornEchoHeadingCheck {
    private static void expect(float got,float expected){
        if(Math.abs(got-expected)>.0001f)throw new AssertionError(got+" != "+expected);
    }
    public static void main(String[] args){
        var h=new HornEchoHeading();
        h.reset(179);h.track(-179);
        expect(h.render(0),179);expect(h.render(.25f),179.5f);
        expect(h.render(.75f),-179.5f);expect(h.render(1),-179);
        h.reset(-179);h.track(179);
        expect(h.render(.25f),-179.5f);expect(h.render(.75f),179.5f);
        h.reset(0);h.track(110);
        expect(h.render(.5f),12);expect(h.render(1),24);
        for(int i=0;i<5;i++)h.track(110);
        expect(h.render(1),110);
        h.track(Float.NaN);expect(h.render(Float.NaN),110);
        h.reset(-765);expect(h.render(1),-45);
        System.out.println("Horn score heading follows the player along the short turn, with wrap-safe interpolation and an angular speed cap.");
    }
}
