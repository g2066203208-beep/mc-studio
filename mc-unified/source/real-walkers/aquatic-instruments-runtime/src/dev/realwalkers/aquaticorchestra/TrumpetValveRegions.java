package dev.realwalkers.aquaticorchestra;

import java.util.*;
/** Three equally sized valves drawn as one Venn diagram. Number order follows the instrument. */
final class TrumpetValveRegions {
    static final int COLS=52, ROWS=48;
    static final double STEP=.020, WIDTH=COLS*STEP, HEIGHT=ROWS*STEP;
    private static final double R=.265;
    private static final double[][] CENTER={{0,.16},{-.156,-.105},{.156,-.105}};
    record Patch(int mask,int x0,int x1,int y,boolean edge){}
    static final List<Patch> PATCHES=patches();
    static final double[][] LABELS=labels();
    static int mask(double x,double y){
        int m=0;
        for(int i=0;i<CENTER.length;i++){
            double dx=x-CENTER[i][0],dy=y-CENTER[i][1];
            if(dx*dx+dy*dy<=R*R)m|=1<<i;
        }
        return m;
    }
    static String name(int m){
        if(m==0)return "全松";
        var b=new StringBuilder();
        for(int i=0;i<3;i++)if((m&(1<<i))!=0){
            if(!b.isEmpty())b.append('+');b.append(i+1);
        }
        return b.toString();
    }
    private static int cell(int i,int j){return mask((i+.5)*STEP-WIDTH/2,(j+.5)*STEP-HEIGHT/2);}
    private static boolean edge(int i,int j,int m){
        return cell(i-1,j)!=m||cell(i+1,j)!=m||cell(i,j-1)!=m||cell(i,j+1)!=m;
    }
    private static List<Patch> patches(){
        var a=new ArrayList<Patch>();
        for(int j=0;j<ROWS;j++)for(int i=0;i<COLS;){
            int m=cell(i,j);
            if(m==0){i++;continue;}
            boolean edge=edge(i,j,m);int end=i+1;
            while(end<COLS&&cell(end,j)==m&&edge(end,j,m)==edge)end++;
            a.add(new Patch(m,i,end,j,edge));i=end;
        }
        return List.copyOf(a);
    }
    private static double[][] labels(){
        double[][] a=new double[8][2];double[] clearance=new double[8];
        for(int j=0;j<ROWS;j++)for(int i=0;i<COLS;i++){
            int m=cell(i,j);if(m==0)continue;
            double x=(i+.5)*STEP-WIDTH/2,y=(j+.5)*STEP-HEIGHT/2,best=1;
            for(var c:CENTER)best=Math.min(best,Math.abs(Math.hypot(x-c[0],y-c[1])-R));
            if(best>clearance[m]){clearance[m]=best;a[m]=new double[]{x,y};}
        }
        return a;
    }
    private TrumpetValveRegions(){}
}
