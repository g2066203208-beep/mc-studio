package dev.realwalkers.aquaticorchestra;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.world.item.ItemDisplayContext;

public final class ModelParseCheck {
    public static void main(String[] args) throws IOException {
        var root=Path.of(args[0]);
        var models=root.resolve("models/item");
        try(var entries=Files.list(models)) {
            if(entries.count()!=13) throw new AssertionError("Unexpected item model count");
        }
        for(String name:ApprovedItems.ALL) {
            try(var reader=Files.newBufferedReader(models.resolve(name+".json"))) {
                var model=BlockModel.fromStream(reader);
                var elements=model.getElements();
                var transform=model.getTransforms().getTransform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
                if(elements.size()<2 || transform==null) throw new AssertionError("Not a held cuboid model: "+name);
                long faces=0;
                for(var e:elements) {
                    if(e.from.x>=e.to.x || e.from.y>=e.to.y || e.from.z>=e.to.z || e.faces.isEmpty())
                        throw new AssertionError("Non-physical element: "+name);
                    faces+=e.faces.size();
                }
                var texture=ImageIO.read(root.resolve("textures/item/"+name+".png").toFile());
                if(texture==null || texture.getWidth()!=texture.getHeight())
                    throw new AssertionError("Missing palette: "+name);
                System.out.println(name+" baked-model input: "+elements.size()+" cuboids, "+faces+" faces; atlas "+texture.getWidth()+"px");
            }
        }
    }
}
