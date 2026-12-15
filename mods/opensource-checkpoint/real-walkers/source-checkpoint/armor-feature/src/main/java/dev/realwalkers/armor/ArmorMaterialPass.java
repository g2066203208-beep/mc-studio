package dev.realwalkers.armor;

import java.awt.image.BufferedImage;
import java.util.*;
import dev.realwalkers.material.PixelFacetMaterials;
import static dev.realwalkers.material.PixelFacetMaterials.*;

/** Bind the shared material style to an armor plan without changing or guessing skin geometry. */
public final class ArmorMaterialPass {
    public record FaceInput(String partId,String faceId,BufferedImage silhouette,Role material) {
        public FaceInput {
            Objects.requireNonNull(partId); Objects.requireNonNull(faceId);
            Objects.requireNonNull(silhouette); Objects.requireNonNull(material);
        }
    }
    public record FaceOutput(String partId,String faceId,Result pixels){}
    private ArmorMaterialPass(){}
    public static List<FaceOutput> generate(ArmorWhiteModel.Model model,List<FaceInput> faces) {
        Objects.requireNonNull(model);Objects.requireNonNull(faces);
        var parts=new HashMap<String,ArmorWhiteModel.Part>();
        for(var p:model.parts())parts.put(p.id(),p);
        var keySet=new HashSet<List<String>>(); var result=new ArrayList<FaceOutput>();
        for(var f:faces){
            if(!parts.containsKey(f.partId()))throw new IllegalArgumentException("unknown armor part "+f.partId());
            if(!keySet.add(List.of(f.partId(),f.faceId())))throw new IllegalArgumentException("duplicate surface "+f.faceId());
            // Trust the approved material classification, not the shape name. Cloth may be a box;
            // metal may be a thin sheet. This avoids silently converting clothed parts into metal.
            var q=PixelFacetMaterials.paint(f.silhouette(),f.material());
            result.add(new FaceOutput(f.partId(),f.faceId(),q));
        }
        return List.copyOf(result);
    }
}
