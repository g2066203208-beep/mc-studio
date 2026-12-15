package dev.realwalkers.armor;

import java.util.*;
import static dev.realwalkers.armor.ArmorWhiteModel.*;
import dev.realwalkers.material.PixelFacetMaterials.Role;

/** Local whole-head preset. All geometry is independently authored on the Minecraft pixel grid. */
public final class ArmorHeadEdit {
    public record Result(Model steve,Model alex,Map<String,Role> materials,int faces) {}
    private ArmorHeadEdit() {}
    public static Result fromDescription(String input,Model steve,Model alex,Role originalMaterial) {
        if(input==null || input.length()>250) throw new IllegalArgumentException("Invalid head edit");
        var clauses=new HashSet<>(Arrays.asList(input.strip().replaceAll("\\s+","").split("[，,、；;。]")));
        boolean target=clauses.remove("重做史蒂夫整个头") | clauses.remove("重做史蒂夫整顶头盔")
            | clauses.remove("重做史蒂夫整个头甲") | clauses.remove("只改史蒂夫整个头甲");
        if(!target || !clauses.stream().allMatch(Set.of("低模","极低模","极简低模","Minecraft方块感","像原版SoulsCraft",
               "不动身体和其余装备","不动艾利克斯","保留艾利克斯","保留原材质")::contains))
            throw new IllegalArgumentException("Conflicting or unsupported whole-head request");
        return lowPolySteve(steve,alex,originalMaterial);
    }

    public static Result lowPolySteve(Model steve,Model alex,Role originalMaterial) {
        Objects.requireNonNull(steve);Objects.requireNonNull(alex);Objects.requireNonNull(originalMaterial);
        var parts=new ArrayList<>(steve.parts().stream().filter(p->!p.id().startsWith("head.")).toList());
        // Omit front, retain a plain shell. Rims and other detail are a texture design, never small added solids.
        var head=List.of(
            new Part("head.lowpoly.shell","head","Five-plane helmet shell with open front",Shape.OPEN_SHELL,
                0,28,-.05,8.5,8.5,8.6,0,0),
            new Part("head.lowpoly.brow","head","Flat upper plane, retain simple rim in texture",Shape.THIN_SHEET,
                0,30.6,-4.39,8.15,2.60,.04,0,-1),
            new Part("head.lowpoly.face","head","Flat lower mask beneath clear eye opening",Shape.THIN_SHEET,
                0,27.1,-4.52,6.5,3.3,.04,0,-1),
            new Part("head.lowpoly.left","head","Single angular left cheek plane",Shape.THIN_SHEET,
                -3.48,27.42,-4.46,.80,3.5,.04,-12,-1),
            new Part("head.lowpoly.right","head","Single angular right cheek plane",Shape.THIN_SHEET,
                 3.48,27.42,-4.46,.80,3.5,.04,12,-1));
        parts.addAll(head);
        var result=assembled(steve.plan(),parts);
        int faces=(int)toObj(assembled(steve.plan(),head)).lines().filter(line->line.startsWith("f ")).count();
        if(faces>16)throw new IllegalStateException("Whole-head face budget exceeded");
        var materials=new LinkedHashMap<String,Role>();
        head.forEach(p->materials.put(p.id(),originalMaterial));
        return new Result(result,alex,Map.copyOf(materials),faces);
    }
}
