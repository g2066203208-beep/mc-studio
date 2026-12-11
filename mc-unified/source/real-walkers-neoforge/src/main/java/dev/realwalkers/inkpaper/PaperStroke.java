package dev.realwalkers.inkpaper;

/** Integer-grid, bounded brush strokes; no gaps at adjacent coplanar block boundaries. */
final class PaperStroke {
    @FunctionalInterface interface Pixel { void put(int x,int y); }
    static boolean raster(int x,int y,int toX,int toY,int maxDelta,Pixel pixel){
        int dx=Math.abs(toX-x),dy=Math.abs(toY-y);
        if(Math.max(dx,dy)>maxDelta)return false;
        int sx=Integer.compare(toX,x),sy=Integer.compare(toY,y),err=dx-dy;
        while(true){
            pixel.put(x,y);
            if(x==toX&&y==toY)return true;
            int twice=2*err;
            if(twice>-dy){err-=dy;x+=sx;}
            if(twice<dx){err+=dx;y+=sy;}
        }
    }
    private PaperStroke(){}
}
