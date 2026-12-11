package dev.realwalkers.inkpaper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import static dev.realwalkers.inkpaper.PaperDomainLayout.*;
public final class PaperDomainLayoutCheck {
    public static void main(String[] args){
        var p=new Vec3(100,75,90);
        var dots=at(List.of(new Dot(new Vec3(0,2,0),1),new Dot(new Vec3(1,3,0),2)),p);
        if(dots.size()!=2||dots.getFirst().swatch()!=1||dots.getLast().swatch()!=2)throw new AssertionError();
        if(dots.getFirst().center().lerp(dots.getLast().center(),.5).distanceToSqr(p)>1e-9)throw new AssertionError();
        var longStroke=new ArrayList<Dot>();for(int i=0;i<300;i++)longStroke.add(new Dot(new Vec3(i,0,-i),0));
        var projection=at(longStroke,p);
        if(projection.size()!=MAX_DOTS||projection.getLast().center().x-projection.getFirst().center().x>8.000001)throw new AssertionError();
        if(!at(List.of(new Dot(new Vec3(Double.NaN,0,0),1)),p).isEmpty())throw new AssertionError();
        System.out.println("PaperDomainLayoutCheck: authored colors/aspect preserved, recentered, bounded size and count, invalid input rejected.");
    }
}
