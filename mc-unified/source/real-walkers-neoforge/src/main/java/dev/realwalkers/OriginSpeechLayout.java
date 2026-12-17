package dev.realwalkers;

/** Pixel-grid geometry shared by the rendered bubble and its pointer hit area. */
final class OriginSpeechLayout {
    private OriginSpeechLayout(){}
    record Box(int x,int y,int width,int height,int tail,boolean docked){
        boolean contains(int px,int py){
            if(px>=x&&px<x+width&&py>=y&&py<y+height)return true;
            return px>=tail-4&&px<=tail+4&&(docked?py>=y-4&&py<y:py>=y+height&&py<y+height+5);
        }
    }
    static Box place(float sx,float sy,int viewW,int viewH,int width,int height){
        final int edge=7;
        int headX=Math.round(sx*viewW),headY=Math.round(sy*viewH);
        int x=Math.clamp(headX-width/2,4,Math.max(4,viewW-width-4));
        boolean docked=headY-height-5<edge;
        int y=Math.clamp(headY-height-5,edge,Math.max(edge,viewH-height-7));
        int tail=Math.clamp(headX,x+7,x+width-8);
        return new Box(x,y,width,height,tail,docked);
    }
    static boolean inFront(float sx,float sy,float w){
        return w>.1f&&Float.isFinite(sx)&&Float.isFinite(sy)&&sx>=-.045f&&sx<=1.045f&&sy<=1.08f;
    }
}
