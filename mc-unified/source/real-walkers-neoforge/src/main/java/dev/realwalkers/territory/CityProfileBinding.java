package dev.realwalkers.territory;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Same entry for every faction. Claim mapping is deliberately explicit and never teleports/places a city. */
public record CityProfileBinding(String claimId,GodoneCityProfile profile){
    public CityProfileBinding{
        Objects.requireNonNull(profile);
        if(claimId==null||claimId.isBlank())throw new IllegalArgumentException("city claim not assigned");
    }
    public Plan plan(long worldSeed,TerritoryHundredPlan.Claim claim,Collection<Survey> survey,Cell hub,
                     Collection<Gate> gates,Predicate<Cell> curtain,CapitalOrganicStreets.RoyalSite protectedSite){
        if(!claimId.equals(claim.id()))throw new IllegalArgumentException("profile belongs to another claim");
        long seed=worldSeed^(long)claimId.hashCode()*0x9e3779b97f4a7c15L;
        return profile.plan(seed,survey,hub,gates,p->p.x()>=claim.minX()&&p.x()<=claim.maxX()&&
            p.z()>=claim.minZ()&&p.z()<=claim.maxZ()&&curtain.test(p),protectedSite);
    }
    public static GodoneCityProfile load(String resource) throws IOException{
        if(resource==null||!resource.matches("[a-z0-9_-]+"))throw new IllegalArgumentException("unsafe or invalid profile resource");
        var in=CityProfileBinding.class.getResourceAsStream("/data/realwalkers/city_profiles/"+resource+".json");
        if(in==null)throw new IOException("No city profile "+resource);
        try(var r=new InputStreamReader(in,StandardCharsets.UTF_8)){return GodoneCityProfile.read(r);}
    }
}
