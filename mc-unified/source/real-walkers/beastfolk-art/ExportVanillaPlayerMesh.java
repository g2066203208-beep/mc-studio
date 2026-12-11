import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.joml.Vector3f;

public final class ExportVanillaPlayerMesh {
    static Field field(Class<?> c,String name) throws Exception {
        var f=c.getDeclaredField(name);f.setAccessible(true);return f;
    }
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        boolean slim=args.length>0&&args[0].equals("slim");
        var root=LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot();
        var names=List.of("head","hat","body","jacket","right_arm","left_arm","right_sleeve","left_sleeve","right_leg","left_leg","right_pants","left_pants");
        System.out.println("{\"slim\":"+slim+",\"parts\":[");
        boolean newPart=true;
        for(var name:names){
            var p=root.getChild(name);var cubes=(List<?>)field(ModelPart.class,"cubes").get(p);
            if(!newPart)System.out.println(",");newPart=false;
            System.out.printf("{\"name\":\"%s\",\"pivot\":[%.8f,%.8f,%.8f],\"faces\":[%n",name,p.x,p.y,p.z);
            boolean firstQuad=true;
            for(var box:cubes){
                var quads=(Object[])field(box.getClass(),"polygons").get(box);
                for(var q:quads){
                    if(!firstQuad)System.out.println(",");firstQuad=false;
                    var n=(Vector3f)field(q.getClass(),"normal").get(q);
                    System.out.printf("{\"normal\":[%.8f,%.8f,%.8f],\"vertices\":[",n.x,n.y,n.z);
                    boolean first=true;
                    for(var v:(Object[])field(q.getClass(),"vertices").get(q)){
                        if(!first)System.out.print(",");first=false;
                        var vc=(Vector3f)field(v.getClass(),"pos").get(v);
                        System.out.printf("[%.8f,%.8f,%.8f,%.8f,%.8f]",vc.x,vc.y,vc.z,field(v.getClass(),"u").getFloat(v),field(v.getClass(),"v").getFloat(v));
                    }
                    System.out.print("]}");
                }
            }
            System.out.print("]}");
        }
        System.out.println("]}");
    }
}
