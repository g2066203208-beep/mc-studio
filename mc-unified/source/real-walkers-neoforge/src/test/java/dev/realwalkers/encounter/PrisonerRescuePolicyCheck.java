package dev.realwalkers.encounter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PrisonerRescuePolicyCheck {
    public static void main(String[] args){
        var a=UUID.randomUUID();var b=UUID.randomUUID();var c=UUID.randomUUID();var outsider=UUID.randomUUID();
        var ordered=new ArrayList<>(List.of(a,b,c));
        require(!PrisonerRescuePolicy.removeOne(ordered,outsider));
        require(PrisonerRescuePolicy.removeOne(ordered,b));
        require(ordered.equals(List.of(a,c)));
        require(!PrisonerRescuePolicy.removeOne(ordered,b));
        require(PrisonerRescuePolicy.allowed(true,false,true,true,true,true,9));
        require(!PrisonerRescuePolicy.allowed(true,false,true,true,true,true,11));
        require(!PrisonerRescuePolicy.allowed(true,false,true,true,true,false,2));
        require(!PrisonerRescuePolicy.allowed(true,true,true,true,true,true,2));
        require(!PrisonerRescuePolicy.allowed(true,false,false,true,true,true,2));
        require(!PrisonerRescuePolicy.allowed(true,false,true,false,true,true,2));
        require(!PrisonerRescuePolicy.allowed(true,false,true,true,false,true,2));
        require(!PrisonerRescuePolicy.allowed(true,false,true,true,true,true,Double.NaN));
        require(PrisonerRescuePolicy.visualPointBudget(.1)==0);
        require(PrisonerRescuePolicy.visualPointBudget(2)>0);
        require(PrisonerRescuePolicy.visualPointBudget(4.9)==10);
        require(PrisonerRescuePolicy.visualPointBudget(6)==0);
        System.out.println("Prisoner rescue: 16 scope, ordered release, interaction and visual budget checks passed.");
    }
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
}
