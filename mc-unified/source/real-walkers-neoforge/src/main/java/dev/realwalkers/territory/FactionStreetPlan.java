package dev.realwalkers.territory;

import java.util.LinkedHashMap;
import java.util.Map;

/** Compact gate and landscaped street along the end of the existing continuous demo road. */
public final class FactionStreetPlan {
    public static final int GATE=FactionRoadJourney.RED_START;
    public record Position(int station,int lane,int rise){}
    public enum Part { STONE, CHISELED, SMOOTH_EDGE, STAIR, WALL, TIMBER, TIMBER_TRIM, LANTERN,
        PLANTER, SHRUB, FLOWERING_SHRUB, RED_FLOWER, WHITE_FLOWER, HEDGE }
    private FactionStreetPlan(){}
    public static Map<Position,Part> build(){
        var p=new LinkedHashMap<Position,Part>();
        for(int side:new int[]{-1,1}){
            // Wooden pavement is on dry ground, separate from the eleven-block wagonway.
            for(int s=GATE+3;s<240;s++)for(int l=7;l<=13;l++){
                p.put(new Position(s,side*l,0),l==7||l==13?Part.TIMBER_TRIM:Part.TIMBER);
            }
            for(int j=0;j<4;j++){
                int station=GATE+8+9*j;
                for(int s=station-1;s<=station+1;s++)p.put(new Position(s,side*7,1),Part.PLANTER);
                p.put(new Position(station-1,side*7,2),Part.HEDGE);
                p.put(new Position(station+1,side*7,2),Part.HEDGE);
                p.put(new Position(station,side*7,2),switch(j){
                    case 0->Part.SHRUB;case 1->Part.WHITE_FLOWER;case 2->Part.FLOWERING_SHRUB;default->Part.RED_FLOWER;
                });
            }
            // Lantern posts line the outside of the pedestrian deck, not the coach path.
            for(int s:new int[]{GATE+5,GATE+22,GATE+37}){
                p.put(new Position(s,side*13,1),Part.CHISELED);
                p.put(new Position(s,side*13,2),Part.WALL);
                p.put(new Position(s,side*13,3),Part.LANTERN);
            }
            // Twin masonry posts and squat wings read as a city threshold, not a freestanding ribbon.
            for(int s=GATE-2;s<=GATE+2;s++)for(int l=6;l<=9;l++)for(int y=1;y<=7;y++){
                var type=y==1||y==6?Part.SMOOTH_EDGE:y==7?Part.CHISELED:Part.STONE;
                if(y==7&&s!=GATE-2&&s!=GATE+2&&l!=6&&l!=9)continue;
                p.put(new Position(s,side*l,y),type);
            }
            for(int l=10;l<=22;l++)for(int y=1;y<=4;y++)
                p.put(new Position(GATE,side*l,y),y==4?Part.SMOOTH_EDGE:Part.STONE);
            for(int l=10;l<=22;l+=3)p.put(new Position(GATE,side*l,5),Part.WALL);
            p.put(new Position(GATE-3,side*7,1),Part.CHISELED);
            p.put(new Position(GATE-3,side*7,2),Part.WALL);
            p.put(new Position(GATE-3,side*7,3),Part.LANTERN);
        }
        // Shallow arched silhouette. All positions above the vehicle envelope.
        for(int s=GATE-1;s<=GATE+1;s++)for(int l=-5;l<=5;l++){
            p.put(new Position(s,l,Math.abs(l)>=4?6:7),Part.STONE);
            p.put(new Position(s,l,8),Part.CHISELED);
            if(Math.abs(l)%3==0)p.put(new Position(s,l,9),Part.WALL);
        }
        return java.util.Collections.unmodifiableMap(p);
    }
}
