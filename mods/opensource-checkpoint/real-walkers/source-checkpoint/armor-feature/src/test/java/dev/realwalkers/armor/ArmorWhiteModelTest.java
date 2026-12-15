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
        var cloth=dev.realwalkers.material.PixelFacetMaterials.Material.CLOTH;
        var role=new dev.realwalkers.material.PixelFacetMaterials.Role(cloth,
            dev.realwalkers.material.PixelFacetMaterials.Feature.FOLD,
            dev.realwalkers.material.PixelFacetMaterials.Light.UPPER_LEFT,0x394048,12);
        String request="只改史蒂夫面罩，不动头盔和其余装备，窄视缝、折边，暗金";
        var patch=ArmorDesignPlanner.editSteveMask(request,a,d,role);
        check(patch.alex()==d && patch.steve().plan()==a.plan(),"Alex and all original plan fields unchanged");
        check(patch.steve().parts().stream().filter(p->!p.id().startsWith("head.mask.")).toList().equals(
            a.parts().stream().filter(p->!p.id().equals("head.guard")).toList()),"non-mask geometry identical");
        check(patch.editedMaskMaterials().values().stream().allMatch(r->r.material()==cloth),"material stays cloth");
        check(patch.editedMaskMaterials().get("head.mask.lower").equals(role)
              && patch.editedMaskMaterials().get("head.mask.lower_rim").rgb()==0x89682f,"only rims recolored");
        check(patch.steve().geometryId().equals(ArmorDesignPlanner.editSteveMask(request,patch.steve(),d,role).steve().geometryId()),
              "repeat is idempotent");
        try{ArmorDesignPlanner.editSteveMask(request+"，重做整个头盔",a,d,role);throw new AssertionError("conflicting scope accepted");}
        catch(IllegalArgumentException expected){}
        try{ArmorDesignPlanner.editSteveMask(request.replace("只改史蒂夫","只改艾利克斯"),a,d,role);throw new AssertionError("wrong actor accepted");}
        catch(IllegalArgumentException expected){}
        for(String wording:List.of("整个头","整顶头盔","整个头甲")) {
            var head=ArmorHeadEdit.fromDescription("重做史蒂夫"+wording+"，极低模，不动艾利克斯",a,d,role);
            check(head.alex()==d && head.steve().plan()==a.plan(),"head scope preserves plan and Alex");
            check(head.steve().parts().stream().filter(p->!p.id().startsWith("head.")).toList().equals(
                a.parts().stream().filter(p->!p.id().startsWith("head.")).toList()),"head scope preserves body");
            check(head.faces()==13 && head.materials().size()==5 && head.materials().values().stream().allMatch(role::equals),
                "13 exported head faces and original material");
        }
        try{ArmorHeadEdit.fromDescription(request,a,d,role);throw new AssertionError("mask only matched whole head");}
        catch(IllegalArgumentException expected){}
        var guardContext=new ArmorSeriesNaming.Context(ArmorSeriesNaming.Character.DILIGENT,
            ArmorSeriesNaming.Profession.GUARD,ArmorSeriesNaming.Duty.SUSTAINED_WATCH,ArmorSeriesNaming.Scene.GATE_NIGHT_WATCH);
        var guardTitle=ArmorSeriesNaming.name(ArmorSeriesNaming.Origin.ORIGINAL_SERIES,guardContext,Optional.empty());
        check(guardTitle.orElseThrow().idiom().equals("有备无患"),"fit from role and scene");
        check(ArmorSeriesNaming.name(ArmorSeriesNaming.Origin.ACQUIRED,guardContext,Optional.empty()).isEmpty(),"do not rename acquired armor");
        check(ArmorSeriesNaming.name(ArmorSeriesNaming.Origin.EXISTING_VARIANT,guardContext,guardTitle)==guardTitle,"preserve established identity");
        check(ArmorSeriesNaming.name(ArmorSeriesNaming.Origin.ORIGINAL_SERIES,
            new ArmorSeriesNaming.Context(ArmorSeriesNaming.Character.COOPERATIVE,ArmorSeriesNaming.Profession.GUARD,
                ArmorSeriesNaming.Duty.SUSTAINED_WATCH,ArmorSeriesNaming.Scene.GATE_NIGHT_WATCH),Optional.empty()).isEmpty(),
            "profession and scene alone do not force a title");
        var core = new Part("core","torso","fixture",Shape.VOLUME,0,0,0,2,2,2,0,-1);
        var plate = new Part("plate","torso","fixture",Shape.VOLUME,0,0,-.8,1,1,.2,30,-1);
        var cape = new Part("torso.mantle","torso","fixture",Shape.THIN_SHEET,0,0,.9,2,2,.04,0,-1);
        var buried = new Part("buried","torso","fixture",Shape.VOLUME,0,0,0,1,1,20,0,-1);
        var layered=ArmorLayerAssembly.build(List.of(core),List.of(plate,buried),List.of(cape));
        check(layered.parts().stream().map(Part::id).toList().equals(List.of("core","plate","torso.mantle")),"ordered stages");
        check(layered.omitted().equals(List.of("buried")),"reject unfittable plates");
        for(int j=1;j<layered.parts().size();j++) for(int k=0;k<j;k++)
            check(!ArmorLayerAssembly.blocked(layered.parts().get(j),layered.parts().get(k)),"no admitted add-on overlap");
        check(c.parts().stream().anyMatch(q->q.id().equals("torso.mantle")),"cold seed accepts real cape");
        var withPendant=create(a.plan(),HangingOrnament.PENDANT);
        check(withPendant.parts().stream().anyMatch(q->q.id().equals("torso.pendant") && q.shape()==Shape.THIN_SHEET),
              "explicit pendant emits separate flat geometry");
        check(!toObj(a).contains("torso.pendant"),"pendant is opt in");
        check(!toObj(withPendant).equals(toObj(a)),"pendant changes export");
        var headOrder=a.parts().stream().map(Part::id).toList();
        for(String headPart:List.of("head.brow","head.guard","head.ridge"))
            check(headOrder.indexOf(headPart)>headOrder.indexOf("right.boot"),"head exterior after complete base "+headPart);
        var hood=create(fromPlannerOutput(PLAN.replace("CREST","HOOD"),123));
        var hoodOrder=hood.parts().stream().map(Part::id).toList();
        check(hoodOrder.indexOf("head.hood_tail")>hoodOrder.indexOf("right.plate0"),"hood tail after exterior phase");
        var byId=new HashMap<String,Part>();
        a.parts().forEach(q->byId.put(q.id(),q));
        check(!ArmorLayerAssembly.blocked(byId.get("left.boot"),byId.get("right.boot")),"paired boots clear");
        check(!ArmorLayerAssembly.blocked(byId.get("left.leg"),byId.get("right.leg")),"paired greaves clear");
        check(!ArmorLayerAssembly.blocked(byId.get("left.leg"),byId.get("left.boot")),"boot/greave vertical clearance");
        Files.createDirectories(Path.of("build/examples"));
        Files.writeString(Path.of("build/examples/language-long-large-fur-no-cape.obj"),toObj(a));
        Files.writeString(Path.of("build/examples/world-cold-forge.obj"),toObj(c));
        Files.writeString(Path.of("build/examples/small-short-smooth.obj"),toObj(small));
        System.out.printf("PASS armor and scoped Steve mask checks | descriptive %d parts | world %d parts | contrast %d parts%n",a.parts().size(),c.parts().size(),small.parts().size());
    }
}
