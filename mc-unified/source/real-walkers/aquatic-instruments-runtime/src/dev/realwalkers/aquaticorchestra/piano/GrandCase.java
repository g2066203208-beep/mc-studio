package dev.realwalkers.aquaticorchestra.piano;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** The approved pearl grand item mesh, adapted in size only to its playable keyboard. */
final class GrandCase {
    record Part(double x,double y,double z,double X,double Y,double Z,int rgb,int faces) {}
    static final List<Part> PARTS=load();

    private static final List<String> SIDES=List.of("north","south","west","east","up","down");
    private static List<Part> load(){
        final String root="/assets/aquaticorchestra/";
        try(var model=GrandCase.class.getResourceAsStream(root+"models/item/grand.json");
            var image=GrandCase.class.getResourceAsStream(root+"textures/item/grand.png")) {
            if(model==null||image==null)throw new IllegalStateException("Missing approved grand piano asset");
            var atlas=ImageIO.read(image);
            var body=new ArrayList<Part>();
            var all=JsonParser.parseReader(new InputStreamReader(model,StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("elements");
            for(var element:all){
                var obj=element.getAsJsonObject();
                var from=obj.getAsJsonArray("from");
                var to=obj.getAsJsonArray("to");
                var faces=obj.getAsJsonObject("faces");
                var uv=faces.entrySet().iterator().next().getValue().getAsJsonObject().getAsJsonArray("uv");
                int rgb=atlas.getRGB((int)((coord(uv,0)+coord(uv,2))*atlas.getWidth()/32),
                    (int)((coord(uv,1)+coord(uv,3))*atlas.getHeight()/32))&0xffffff;
                // The display-item original has a stylized keyboard. Substitute
                // its one strip with our existing exact 88 click targets only.
                if(coord(from,2)>=13.349 && (rgb==0xf1e6cb||rgb==0xe6d7bb||rgb==0x29384a))continue;
                int mask=0;
                for(int i=0;i<SIDES.size();i++) if(faces.has(SIDES.get(i)))mask|=1<<i;
                // Rotate 180° around vertical so the keyboard faces the player.
                mask=(mask&48)|((mask&1)<<1)|((mask&2)>>1)|((mask&4)<<1)|((mask&8)>>1);
                body.add(new Part(x(to),y(from),z(to),x(from),y(to),z(from),rgb,mask));
            }
            if(body.size()!=388)throw new IllegalStateException("Unexpected grand source body: "+body.size()+" parts");
            return List.copyOf(body);
        }catch(IOException e){throw new IllegalStateException("Cannot load approved grand case",e);}
    }
    private static double coord(JsonArray a,int i){return a.get(i).getAsDouble();}
    // Original key-bed span 3.05882..12.94118; 52 whites at .034.
    private static double x(JsonArray a){return (8-coord(a,0))*(52*.034/(12.94118-3.05882));}
    // Anchor the original floor contacts at y=0 and key-bed top at y=1.015.
    private static double y(JsonArray a){return (coord(a,1)-1.61765)*(1.015/(8.20588-1.61765));}
    // Original front lip is z=15, keyboard rear join z=13.35.
    private static double z(JsonArray a){return .94+(15-coord(a,2))*(.24/(15-13.35));}
    private GrandCase(){}
}
