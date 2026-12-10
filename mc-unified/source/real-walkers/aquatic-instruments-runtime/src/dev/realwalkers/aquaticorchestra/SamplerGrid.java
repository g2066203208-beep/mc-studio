package dev.realwalkers.aquaticorchestra;

/** Ray/plane intersection for the physical 4x4 strike surface. */
final class SamplerGrid {
    static final double Z=2.76,CY=1.39,STEP=.376,FACE=.157;
    static final String[] SAMPLES={
        "008_kick04","009_kick06","015_snare09","016_snare14",
        "003_closedhihat01-01","004_closedhihat02-01","012_openhihat02-01","005_cymbal01-01",
        "010_lowtom02-01","011_midtom02-01","007_hightom02-01","006_cymbal02",
        "001_clap01","002_claves01","013_shaker04","014_shakerlong01"
    };
    static final String[] LABEL={
        "底鼓 1","底鼓 2","军鼓 1","军鼓 2",
        "闭镲 1","闭镲 2","开镲","大镲",
        "低嗵","中嗵","高嗵","短镲",
        "拍手","梆子","短沙锤","长沙锤"
    };
    static final int[] GUIDE={0,4,2,5,1,6,3,12,8,9,10,11,14,15,13,7};
    static double x(int pad){return (1.5-(pad%4))*STEP;}
    static double y(int pad){return CY+(1.5-pad/4)*STEP;}
    static int ray(double ox,double oy,double oz,double dx,double dy,double dz){
        if(dz<.02)return -1;
        double t=(Z-oz)/dz;
        if(t<=0||t>5.5)return -1;
        double vx=ox+t*dx,vy=oy+t*dy;
        int col=(int)Math.floor(2-vx/STEP),row=(int)Math.floor(2+(CY-vy)/STEP);
        if(col<0||col>3||row<0||row>3)return -1;
        int p=row*4+col;
        return Math.abs(vx-x(p))<=FACE&&Math.abs(vy-y(p))<=FACE?p:-1;
    }
    private SamplerGrid(){}
}
