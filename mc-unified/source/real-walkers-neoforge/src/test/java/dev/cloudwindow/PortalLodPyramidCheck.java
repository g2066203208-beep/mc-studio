package dev.cloudwindow;

import java.util.ArrayList;

public final class PortalLodPyramidCheck {
    public static void main(String[] ignored){
        var columns=new ArrayList<PortalLodPyramid.Sample>();
        for(int i=0;i<64;i++)columns.add(new PortalLodPyramid.Sample(50,i));
        columns.set(43,new PortalLodPyramid.Sample(95,400));
        var levels=PortalLodPyramid.build(8,columns);
        expect(levels.size()==4,"8/4/2/1 levels");
        expect(levels.get(3).at(0,0).equals(columns.get(43)),"ridge and its matching material survive");
        expect(PortalLodPyramid.pickForPixelBudget(levels,.5).stride()==1,"near keeps full detail");
        expect(PortalLodPyramid.pickForPixelBudget(levels,5.0).stride()==4,"far chooses at most one-screen-pixel detail");
        expect(PortalLodPyramid.pickForPixelBudget(levels,100.0).side()==1,"furthest uses coarsest represented level");
        try{PortalLodPyramid.build(8,columns.subList(0,63));throw new AssertionError("incomplete input accepted");}
        catch(IllegalArgumentException expected){}
        System.out.println("Portal LOD: near detail, far selection, ridge material and incomplete-input guard passed");
    }
    static void expect(boolean result,String name){if(!result)throw new AssertionError(name);}
}
