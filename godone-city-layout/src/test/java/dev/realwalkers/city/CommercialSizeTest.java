package dev.realwalkers.city;
import java.util.*;
public final class CommercialSizeTest {
    static void check(boolean passed){if(!passed)throw new AssertionError();}
    public static void main(String... args){
        var seen=new HashSet<Integer>();
        for(int seed=0;seed<2000;seed++){
            int n=CommercialCityEndpoints.requestedSize(seed,"trade_north","auto");
            check(n>=500&&n<=600&&n==CommercialCityEndpoints.requestedSize(seed,"trade_north","500:600"));
            seen.add(n);
        }
        check(seen.size()==101);
        var pairs=new HashSet<Integer>();
        for(int id=0;id<256;id++){
            int size=CommercialCityEndpoints.requestedSize(123,"city_"+id,"510:570");
            check(size>=510&&size<=570);
            pairs.add(size);
        }
        check(pairs.size()>30);
        check(CommercialCityEndpoints.requestedSize(123,"test","550")==550);
        try{
            CommercialCityEndpoints.requestedSize(123,"test","450:620");
            throw new AssertionError();
        }catch(IllegalArgumentException expected){}
        System.out.println("Stable per-city bounded draws verified, inclusive endpoints and fixed QA fixture retained");
    }
}
