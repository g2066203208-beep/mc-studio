package dev.realwalkers.camp;
import java.util.List;
import dev.realwalkers.camp.PrayerPerimeter.Prayer;
public class PrayerPerimeterCheck {
    static void check(boolean pass){if(!pass)throw new AssertionError();}
    static double length(List<Prayer> p){return PrayerPerimeter.outline(p).stream().mapToDouble(e->Math.abs(e.x1()-e.x0())+Math.abs(e.z1()-e.z0())).sum();}
    public static void main(String[] args){
        Prayer a=new Prayer(.375,-.25,2);
        check(PrayerPerimeter.outline(List.of()).isEmpty());
        check(PrayerPerimeter.outline(List.of(a)).size()==4);
        check(length(List.of(a))==16);
        check(length(List.of(a,a))==16);
        check(length(List.of(a,new Prayer(2.375,-.25,2)))==20);
        check(length(List.of(a,new Prayer(4.375,-.25,2)))==24);
        check(length(List.of(a,new Prayer(8.375,-.25,2)))==32);
        check(length(List.of(a,new Prayer(2.375,1.75,2)))==24);
        check(PrayerPerimeter.outline(List.of(a)).stream().anyMatch(e->e.x0()==-1.625 && e.z0()==-2.25));
        System.out.println("9 exact perimeter assertions passed");
    }
}
