package dev.realwalkers.armor;

import java.util.*;
import dev.realwalkers.material.PixelFacetMaterials.Role;
import static dev.realwalkers.armor.ArmorWhiteModel.*;

/** Closed vocabulary for a local Steve mask redesign; does not invoke the full-armor planner. */
public final class ArmorMaskEdit {
    public enum Rim { ORIGINAL, DARK_GOLD }
    public record Spec(Rim rim) {
        public Spec { Objects.requireNonNull(rim); }
    }
    public record Result(Model steve, Model alex, Map<String,Role> editedMaskMaterials) {}
    private ArmorMaskEdit() {}

    public static Spec fromDescription(String text) {
        if(text==null || text.length()>240) throw new IllegalArgumentException("Unsupported edit description");
        text=text.strip().replaceAll("\\s+","");
        var clauses=new HashSet<>(Arrays.asList(text.split("[，,、；;。]")));
        boolean gold=clauses.remove("暗金") | clauses.remove("暗金边");
        if(!(clauses.remove("只改史蒂夫面罩") | clauses.remove("仅修改史蒂夫面罩"))
            || !(clauses.remove("窄视缝") | clauses.remove("窄横视缝"))
            || !(clauses.remove("折边") | clauses.remove("分层折边"))
            || !clauses.stream().allMatch(Set.of("不动头盔和其余装备","不改头盔和其他装备",
                "不动艾利克斯","保留艾利克斯","不改艾莉克斯","保留原材质")::contains))
            throw new IllegalArgumentException("Unsupported or conflicting mask-only edit");
        return new Spec(gold?Rim.DARK_GOLD:Rim.ORIGINAL);
    }

    public static Result redesignSteve(Model steve, Model alex, Role originalMask, Spec spec) {
        Objects.requireNonNull(steve);Objects.requireNonNull(alex);
        Objects.requireNonNull(originalMask);Objects.requireNonNull(spec);
        var old=steve.parts().stream().filter(p->p.id().equals("head.guard") || p.id().startsWith("head.mask.")).toList();
        if(old.isEmpty()) throw new IllegalArgumentException("No independently editable base mask");
        var kept=new ArrayList<>(steve.parts());
        kept.removeAll(old);
        // Original sampled facets: a shallow face panel, open horizontal eye band, and stepped cheek edges.
        // These are independently authored model-pixel proportions, not reference vertices or textures.
        var roles=new LinkedHashMap<String,Role>();
        Role rim=spec.rim()==Rim.DARK_GOLD
            ? new Role(originalMask.material(),originalMask.feature(),originalMask.light(),0x89682f,originalMask.seed())
            : originalMask;
        panel(kept,roles,"upper",0,30.52,-4.73,6.7,.46,.12,0,rim);
        panel(kept,roles,"lower",0,28.40,-4.80,5.25,2.35,.34,0,originalMask);
        panel(kept,roles,"lower_rim",0,29.82,-4.95,5.60,.40,.12,0,rim);
        panel(kept,roles,"center_bridge",0,30.17,-4.93,.84,.45,.19,0,originalMask);
        for(int side:new int[]{-1,1}){
            String s=side<0?"left":"right";
            panel(kept,roles,s+"_cheek",side*2.94,28.92,-4.71,1.03,2.40,.32,side*15,originalMask);
            panel(kept,roles,s+"_rim",side*3.44,29.05,-4.59,.34,2.50,.16,side*13,rim);
        }
        return new Result(assembled(steve.plan(),kept),alex,Map.copyOf(roles));
    }

    private static void panel(List<Part> parts,Map<String,Role> roles,String name,double x,double y,double z,
                              double w,double h,double d,double turn,Role role){
        var key="head.mask."+name;
        parts.add(new Part(key,"head","Independent mask panel: "+name,Shape.VOLUME,x,y,z,w,h,d,turn,-1));
        roles.put(key,role);
    }
}
