package dev.realwalkers.material;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static dev.realwalkers.material.PixelFacetMaterials.*;

public final class PixelFacetMaterialsTest {
    static void check(boolean x,String s){if(!x)throw new AssertionError(s);}
    public static void main(String[] a)throws Exception{
        var mask=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++)
          if(y>=1&&y<=14&&x>=1&&x<=14&&(x+y>=5)&&(x-y<=11)&&(x+y<=25)&&(y-x<=12))
            mask.setRGB(x,y,0xff0b0b0b);
        mask.setRGB(4,3,0x80440044);
        Files.createDirectories(Path.of("build/materials"));
        var signatures=new HashSet<Long>();
        for(var m:Material.values()){
            var role=new Role(m,m==Material.CLOTH?Feature.FOLD:Feature.BEVEL,Light.UPPER_LEFT,0x98704f,521);
            var q=paint(mask,role);
            check(q.crc()==paint(mask,role).crc(),"determinism "+m);
            check(q.colors()>=3&&q.colors()<=7,"bounded palette "+m);
            check(signatures.add(q.crc()),"same mask & color but distinct surfaces "+m);
            for(int y=0;y<16;y++)for(int x=0;x<16;x++)
                check((q.atlas().getRGB(x,y)>>>24)==(mask.getRGB(x,y)>>>24),"alpha preserved "+m);
            if(m==Material.METAL)check(q.highlights()>0&&q.highlights()<=q.painted()*8/100,"tight metallic highlights");
            if(m==Material.CLOTH||m==Material.WOOD||m==Material.STONE||m==Material.LEATHER)
                check(q.highlights()==0&&q.edgeAccents()==0,"no metal rim on matte material");
            if(m==Material.METAL)check(q.crc()!=paint(mask,new Role(m,Feature.BEVEL,Light.UPPER_RIGHT,0x98704f,521)).crc(),"light direction");
            ImageIO.write(q.atlas(),"PNG",Path.of("build/materials",m.name().toLowerCase(Locale.ROOT)+".png").toFile());
            System.out.printf("%s colors=%d rim=%d highlight=%d crc=%08x%n",m,q.colors(),q.edgeAccents(),q.highlights(),q.crc());
        }
        var plan=dev.realwalkers.armor.ArmorWhiteModel.fromWorld(
            new dev.realwalkers.armor.ArmorWhiteModel.Context("山口城","cold","forge",3,4125));
        var model=dev.realwalkers.armor.ArmorWhiteModel.create(plan);
        var g=new dev.realwalkers.armor.ArmorMaterialPass.FaceInput("head.shell","front",mask,
            new Role(Material.METAL,Feature.BEVEL,Light.UPPER_LEFT,0x98704f,15));
        var cloth=new dev.realwalkers.armor.ArmorMaterialPass.FaceInput("torso.mantle","back",mask,
            new Role(Material.CLOTH,Feature.FOLD,Light.UPPER_LEFT,0x98704f,15));
        var out=dev.realwalkers.armor.ArmorMaterialPass.generate(model,List.of(g,cloth));
        check(out.size()==2&&out.get(0).pixels().highlights()>0&&out.get(1).pixels().highlights()==0,
             "real generated armor takes shared role-aware style");
        try{dev.realwalkers.armor.ArmorMaterialPass.generate(model,List.of(g,g));throw new AssertionError("duplicated surface accepted");}
        catch(IllegalArgumentException expected){}
        System.out.println("PASS shared style on generated armor, preserving distinct cloth and metal");
    }
}
