package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;

/** Far-view height/material summaries only. Never used as a chunk or collision substitute. */
final class PortalLodPyramid {
    record Sample(int height,int material) {}
    record Layer(int side,int stride,List<Sample> corners) {
        Sample at(int x,int z){ return corners.get(z*side+x); }
    }

    static List<Layer> build(int side,List<Sample> columns){
        if(side<1||side>512||(side&(side-1))!=0||columns.size()!=side*side)
            throw new IllegalArgumentException("LOD footprint must be a complete power-of-two square");
        var levels=new ArrayList<Layer>();
        var child=new Layer(side,1,List.copyOf(columns));
        levels.add(child);
        while(child.side()>1){
            int nextSide=child.side()/2;
            var merged=new ArrayList<Sample>(nextSide*nextSide);
            for(int z=0;z<nextSide;z++)for(int x=0;x<nextSide;x++){
                Sample a=child.at(2*x,2*z),b=child.at(2*x+1,2*z);
                Sample c=child.at(2*x,2*z+1),d=child.at(2*x+1,2*z+1);
                Sample surface=a;
                for(Sample sample:List.of(b,c,d))
                    if(sample.height()>surface.height())surface=sample;
                // Preserve the highest skyline and its actual material, not an invented average color.
                merged.add(surface);
            }
            child=new Layer(nextSide,child.stride()*2,List.copyOf(merged));
            levels.add(child);
        }
        return List.copyOf(levels);
    }

    static Layer pickForPixelBudget(List<Layer> levels,double blocksPerPixel){
        if(levels.isEmpty()||!Double.isFinite(blocksPerPixel)||blocksPerPixel<0)
            throw new IllegalArgumentException("invalid projection budget");
        Layer chosen=levels.getFirst();
        for(Layer next:levels){
            if(next.stride()>blocksPerPixel)break;
            chosen=next;
        }
        return chosen;
    }

    private PortalLodPyramid(){}
}
