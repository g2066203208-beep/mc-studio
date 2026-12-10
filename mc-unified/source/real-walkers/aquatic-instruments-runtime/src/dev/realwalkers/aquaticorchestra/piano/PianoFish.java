package dev.realwalkers.aquaticorchestra.piano;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Embedded approved fish; no aquaticdrums classes or resources at runtime. */
public final class PianoFish {
    public record Box(float x,float y,float z,float X,float Y,float Z,int color,int mask) {}
    public static final List<List<List<Box>>> MESHES=load();
    private static List<List<List<Box>>> load() {
        var rows=new ArrayList<List<List<Box>>>();
        try(var raw=PianoFish.class.getResourceAsStream("/assets/aquaticorchestra/piano/fish-voxels.json")){
            if(raw==null)throw new IllegalStateException("Missing embedded piano fish archive");
            var json=JsonParser.parseReader(new InputStreamReader(raw,StandardCharsets.UTF_8)).getAsJsonObject();
            for(var fish:json.getAsJsonArray("fish")){
                var frames=new ArrayList<List<Box>>();
                for(var f:fish.getAsJsonObject().getAsJsonArray("frames")){
                    var flat=f.getAsJsonArray();
                    var a=new ArrayList<Box>();
                    for(int i=0;i<flat.size();i+=8)
                        a.add(new Box(flat.get(i).getAsFloat(),flat.get(i+1).getAsFloat(),flat.get(i+2).getAsFloat(),
                                      flat.get(i+3).getAsFloat(),flat.get(i+4).getAsFloat(),flat.get(i+5).getAsFloat(),
                                      flat.get(i+6).getAsInt(),flat.get(i+7).getAsInt()));
                    frames.add(List.copyOf(a));
                }
                rows.add(List.copyOf(frames));
            }
        } catch(java.io.IOException e){throw new IllegalStateException("Cannot read piano fish geometry",e);}
        return List.copyOf(rows);
    }
    private PianoFish(){}
}
