package dev.realwalkers.worldgen;

import java.util.HashSet;

public final class MedievalCurtainCheck {
    public static void main(String[] args) {
        int checked=0;
        for(int seed=-50;seed<50;seed++){
            var courses=new HashSet<Integer>();
            for(int u=-400;u<=400;u++){
                int h=MedievalCurtain.height(seed,u,504);
                need(h>=21&&h<=24,"capital crown height");
                need(Math.abs(h-MedievalCurtain.height(seed,u+1,504))<=1,"split crown at a seam");
                int d=MedievalCurtain.towerDistance(seed,u,u);
                if(Math.abs(u)<33)need(d>5,"tower intrudes on gate");
                for(int y=1;y<h;y++)courses.add(MedievalCurtain.course(seed,u,y,1));
                checked++;
            }
            need(courses.size()>=5,"masonry lacks a stone course");
        }
        System.out.println("GODONE_CURTAIN_PROFILE_PASS columns="+checked);
    }
    private static void need(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
