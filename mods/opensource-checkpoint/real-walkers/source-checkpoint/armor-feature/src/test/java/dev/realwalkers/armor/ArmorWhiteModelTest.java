package dev.realwalkers.armor;
import java.nio.file.*;
import java.util.*;
import static dev.realwalkers.armor.ArmorWhiteModel.*;

public final class ArmorWhiteModelTest {
    static final String PLAN="""
       helmet=CREST
       mantle=NONE
       weight=HEAVY
       shoulder=LAYERED
       faceGuard=true
       symmetric=true
       length=LONG
       scale=LARGE
       surface=FUR
       """;
    static void check(boolean cond,String msg){if(!cond)throw new AssertionError(msg);}
    static double width(Model m,String id){return m.parts().stream().filter(p->p.id().equals(id)).findFirst().orElseThrow().dx();}
    static double height(Model m,String id){return m.parts().stream().filter(p->p.id().equals(id)).findFirst().orElseThrow().dy();}
    public static void main(String[] args)throws Exception{
        check(Integer.parseInt(learningProfile().getProperty("referenceParts"))==29,"source matching");
        var pool=new HashSet<String>();
        var a=ArmorDesignPlanner.fromDescription("修长宽大的重甲，毛茸茸的毛领，不要披风",123,(instruction,description)->PLAN,pool);
        check(a.parts().stream().noneMatch(p->p.id().contains("mantle")),"no cape");
        check(a.parts().stream().anyMatch(p->p.id().contains("pile")),"fur is geometry");
        check(a.parts().stream().anyMatch(p->p.id().contains("apron")),"length without cape");
        var small=create(fromPlannerOutput(PLAN.replace("LARGE","SMALL").replace("LONG","SHORT").replace("FUR","SMOOTH"),123));
        check(width(a,"left.plate0")>width(small,"left.plate0"),"size trait changes mesh");
        check(height(a,"torso.apron")>height(small,"torso.apron"),"length trait changes mesh");
        check(small.parts().stream().noneMatch(p->p.id().contains("pile")),"smooth trait removes tufts");
        check(create(a.plan()).geometryId().equals(a.geometryId()),"seed reproducible");
        check(!unique(a.plan(),pool).geometryId().equals(a.geometryId()),"unique geometry, not just rename");
        var c=create(fromWorld(new Context("山口城","cold","forge",3,4125)));
        var d=create(fromWorld(new Context("山口城","dry","wood",3,4125)));
        check(c.plan().surface()==Surface.FUR && c.plan().mantle()==Mantle.LONG,"cold world creates warm silhouette");
        check(c.plan().weight()==Weight.HEAVY && d.plan().weight()==Weight.LIGHT,"craft influences geometry");
        try{ArmorDesignPlanner.fromDescription("不要披风",123,(i,x)->PLAN.replace("NONE","LONG"),pool);throw new AssertionError("ignored prohibition");}
        catch(IllegalArgumentException expected){}
        try{fromPlannerOutput(PLAN+"script=untrusted\n",1);throw new AssertionError("unknown field trusted");}
        catch(IllegalArgumentException expected){}
        Files.createDirectories(Path.of("build/examples"));
        Files.writeString(Path.of("build/examples/language-long-large-fur-no-cape.obj"),toObj(a));
        Files.writeString(Path.of("build/examples/world-cold-forge.obj"),toObj(c));
        Files.writeString(Path.of("build/examples/small-short-smooth.obj"),toObj(small));
        System.out.printf("PASS 13 checks | descriptive %d parts | world %d parts | contrast %d parts%n",a.parts().size(),c.parts().size(),small.parts().size());
    }
}
