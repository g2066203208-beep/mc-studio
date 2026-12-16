package dev.realwalkers.camp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Exact X/Z boundary of the union for one faith. Height is a renderer concern. */
public final class PrayerPerimeter {
    public record Prayer(double x,double z,double radius) {
        public Prayer {
            if(!Double.isFinite(x)||!Double.isFinite(z)||!Double.isFinite(radius)
               ||Math.abs(x)>29_999_984 || Math.abs(z)>29_999_984 || radius<=0||radius>64
               ||x-radius==x||z-radius==z||x+radius==x||z+radius==z)
                throw new IllegalArgumentException("invalid prayer footprint");
        }
        boolean covers(double px,double pz) {
            return px>=x-radius&&px<=x+radius&&pz>=z-radius&&pz<=z+radius;
        }
    }
    public record Edge(double x0,double z0,double x1,double z1) {}
    private PrayerPerimeter() {}

    public static List<Edge> outline(List<Prayer> prayers) {
        if(prayers.size()>32)throw new IllegalArgumentException("camp ward capacity exceeded");
        var xs=Arrays.stream(prayers.stream().flatMapToDouble(p->java.util.stream.DoubleStream.of(p.x-p.radius,p.x+p.radius)).toArray()).distinct().sorted().toArray();
        var zs=Arrays.stream(prayers.stream().flatMapToDouble(p->java.util.stream.DoubleStream.of(p.z-p.radius,p.z+p.radius)).toArray()).distinct().sorted().toArray();
        if(xs.length<2 || zs.length<2)return List.of();
        boolean[][] in=new boolean[xs.length-1][zs.length-1];
        for(int i=0;i<in.length;i++)for(int j=0;j<in[i].length;j++)
            for(Prayer p:prayers)if(p.covers(xs[i]+(xs[i+1]-xs[i])/2,zs[j]+(zs[j+1]-zs[j])/2)){
                in[i][j]=true;break;
            }
        var out=new ArrayList<Edge>();
        for (int i=0;i<xs.length;i++) {
            int start=-1, prior=0;
            for(int j=0;j<zs.length;j++){
                int dir=j==zs.length-1?0:(i>0&&in[i-1][j]?1:0)-(i<in.length&&in[i][j]?1:0);
                if(dir==prior)continue;
                if(prior!=0)out.add(prior>0?new Edge(xs[i],zs[start],xs[i],zs[j]):new Edge(xs[i],zs[j],xs[i],zs[start]));
                start=j;prior=dir;
            }
        }
        for (int j=0;j<zs.length;j++) {
            int start=-1, prior=0;
            for(int i=0;i<xs.length;i++){
                int dir=i==xs.length-1?0:(j>0&&in[i][j-1]?1:0)-(j<zs.length-1&&in[i][j]?1:0);
                if(dir==prior)continue;
                if(prior!=0)out.add(prior>0?new Edge(xs[i],zs[j],xs[start],zs[j]):new Edge(xs[start],zs[j],xs[i],zs[j]));
                start=i;prior=dir;
            }
        }
        return List.copyOf(out);
    }
}
