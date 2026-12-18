package dev.realwalkers.worldgen;

/** Shared, seeded cross-section. Coordinates are world-aligned so a bay spans chunk seams. */
final class MedievalCurtain {
    private MedievalCurtain() {}
    static int height(long seed,int along,int size) {
        int phase=(int)Math.floorMod(seed,94L);
        int t=Math.floorMod(along+phase,94);
        return (size>=400?21:size>=220?19:17) + Math.min(t,94-t)/12;
    }
    static int towerDistance(long seed,int along,int fromGate) {
        if(Math.abs((long)fromGate)<33)return 100;
        int bay=Math.floorDiv(along,48), nearest=100;
        for(int b=bay-1;b<=bay+1;b++){
            int center=b*48+17+(int)Math.floorMod(ClaimCityLayout.mix(seed+b*0x9e3779b97f4a7c15L),15L);
            nearest=Math.min(nearest,Math.abs(along-center));
        }
        return nearest;
    }
    static int course(long seed,int along,int level,int depth){
        long zone=ClaimCityLayout.mix(seed+Math.floorDiv(along,7)*157L+Math.floorDiv(level+2,4)*439L);
        long detail=ClaimCityLayout.mix(seed+along*0x9e3779b97f4a7c15L+level*227L+depth*33L);
        int n=(int)(detail&31);
        if(level<=4)return level==4?3:(n<6?1:4);
        if((zone&15)<=2&&n<17)return 2;
        return n<3?1:0;
    }
}
