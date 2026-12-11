package dev.realwalkers.inkpaper;
import java.util.ArrayList;
public final class PaperStrokeCheck {
    record Dot(int x,int y){}
    static void require(boolean c){if(!c)throw new AssertionError();}
    public static void main(String...args){
        var line=new ArrayList<Dot>();PaperStroke.Pixel paint=(x,y)->line.add(new Dot(x,y));
        require(PaperStroke.raster(-2,0,19,8,32,paint));
        require(line.getFirst().equals(new Dot(-2,0))&&line.getLast().equals(new Dot(19,8))&&line.size()==22);
        for(int i=1;i<line.size();i++){
            var a=line.get(i-1);var b=line.get(i);
            require(Math.abs(a.x-b.x)<=1&&Math.abs(a.y-b.y)<=1);
        }
        line.clear();require(!PaperStroke.raster(0,0,33,0,32,paint));require(line.isEmpty());
        require(PaperStroke.raster(0,2,0,-3,32,paint)&&line.size()==6);
        System.out.println("PaperStrokeCheck: contiguous across block-grid edges, negative coordinates, bounded jumps.");
    }
}
