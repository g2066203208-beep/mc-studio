package dev.realwalkers.territory;

import com.google.gson.*;
import java.io.Reader;
import java.util.*;
import java.util.function.Predicate;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Shared configuration and planning entry. Does not infer a claim or directly write the world. */
public record GodoneCityProfile(String id, Layout layout) {
    public GodoneCityProfile {
        if(id==null||!id.matches("[a-z0-9_-]{1,48}(:[a-z0-9_-]{1,48})?"))throw new IllegalArgumentException("invalid city profile id");
        Objects.requireNonNull(layout);
    }
    public record Layout(int vehicleWidth,int pedestrianWidth,int minBuiltPermille,int maxBuiltPermille,
                         int minHousingPermille,int minimumShops,int minimumWorkshops,boolean organic){
        public Layout{
            if(vehicleWidth<5||vehicleWidth>11||(vehicleWidth&1)==0||pedestrianWidth<3||pedestrianWidth>7||
               (pedestrianWidth&1)==0||pedestrianWidth>=vehicleWidth||minBuiltPermille<0||
               maxBuiltPermille>1000||minBuiltPermille>maxBuiltPermille||minHousingPermille<0||
               minHousingPermille>maxBuiltPermille||minimumShops<1||minimumShops>24||
               minimumWorkshops<1||minimumWorkshops>64)
                throw new IllegalArgumentException("invalid city layout constraints");
        }
    }
    public static final Layout LEGACY_VILLAGE=new Layout(9,5,350,580,170,3,1,false);
    public static GodoneCityProfile read(Reader from){
        var obj=JsonParser.parseReader(from).getAsJsonObject();
        var mode=obj.get("id");if(mode==null||!mode.isJsonPrimitive()||!mode.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("missing city profile id");
        var l=obj.getAsJsonObject("layout");
        if(l==null)throw new IllegalArgumentException("missing layout");
        return new GodoneCityProfile(mode.getAsString(),new Layout(number(l,"vehicleWidth"),number(l,"pedestrianWidth"),
            number(l,"minBuiltPermille"),number(l,"maxBuiltPermille"),number(l,"minHousingPermille"),
            number(l,"minimumShops"),number(l,"minimumWorkshops"),requiredBoolean(l,"organic")));
    }
    private static boolean requiredBoolean(JsonObject l,String key){
        var a=l.get(key);
        if(a==null||!a.isJsonPrimitive()||!a.getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException("invalid "+key);
        return a.getAsBoolean();
    }
    private static int number(JsonObject l,String key){
        var a=l.get(key);
        if(a==null||!a.isJsonPrimitive()||!a.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("invalid "+key);
        try{return a.getAsBigDecimal().intValueExact();}catch(ArithmeticException e){throw new IllegalArgumentException("invalid "+key,e);}
    }
    public Plan plan(long seed,Collection<Survey> survey,Cell plaza,Collection<Gate> gates,
                     Predicate<Cell> insideClaim,CapitalOrganicStreets.RoyalSite reservedSite){
        return VillageCapitalInteriorPlan.plan(seed,survey,plaza,gates,insideClaim,reservedSite,layout);
    }
}
