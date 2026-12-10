package dev.realwalkers.aquaticorchestra.piano;

public final class GrandCaseCheck {
    public static void main(String[] args){
        var parts=GrandCase.PARTS;
        var colors=new java.util.HashSet<Integer>();
        double high=0;
        for(var p:parts) {
            if(!(p.x()<p.X()&&p.y()<p.Y()&&p.z()<p.Z()&&p.faces()>0&&p.faces()<64))
                throw new AssertionError("Invalid original mesh face");
            colors.add(p.rgb());high=Math.max(high,p.Y());
        }
        if(parts.size()!=388||colors.size()<9||high<1.9)
            throw new AssertionError("Grand piano case lost source geometry");
        System.out.println("Grand restoration: "+parts.size()+" original case cuboids, "+colors.size()+" original colors.");
    }
}
