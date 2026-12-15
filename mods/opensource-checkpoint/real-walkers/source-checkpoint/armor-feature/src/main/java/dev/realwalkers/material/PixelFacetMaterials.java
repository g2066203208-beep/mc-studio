package dev.realwalkers.material;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/** Shared pixel-art material pass for any small UV surface, independent of armor topology. */
public final class PixelFacetMaterials {
    public enum Material { METAL, CLOTH, LEATHER, WOOD, STONE, CERAMIC }
    public enum Feature { PLANE, FOLD, RECESS, BEVEL }
    public enum Light { UPPER_LEFT, UPPER_RIGHT, UPPER_CENTER }
    public enum Detail { HARD_RIM, BROAD_FOLD, STITCH, GRAIN, LAYERED_CHIP, SMOOTH_RIM }
    public record Role(Material material,Feature feature,Light light,int rgb,long seed) {
        public Role {
            Objects.requireNonNull(material);Objects.requireNonNull(feature);Objects.requireNonNull(light);
            if((rgb&0xff000000)!=0)throw new IllegalArgumentException("base color must be 24-bit RGB");
        }
    }
    public record Result(BufferedImage atlas,int painted,int edgeAccents,int highlights,int colors,long crc) {}
    private record Style(int span,int rimPercent,int brightPercent,Detail detail,int levels){}
    private static final EnumMap<Material,Style> STYLES=load();
    private PixelFacetMaterials(){}
    private static EnumMap<Material,Style> load(){
        var p=new Properties();
        try(var in=Objects.requireNonNull(PixelFacetMaterials.class.getResourceAsStream(
                "/data/realwalkers/material_style/pixel_facets_v1.properties"),"material style is missing")){
            p.load(in);
            if(!"nearest".equals(p.getProperty("style.filter")))throw new IllegalStateException("pixel art must use nearest");
        }catch(IOException e){throw new UncheckedIOException(e);}
        var result=new EnumMap<Material,Style>(Material.class);
        for(var k:Material.values()){
            String[] a=p.getProperty(k.name()).split(",");
            result.put(k,new Style(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),
                        Detail.valueOf(a[3]),Integer.parseInt(a[4])));
        }
        return result;
    }
    /** The caller supplies the approved silhouette mask; alpha is preserved exactly. RGB is generated from the role only. */
    public static Result paint(BufferedImage mask,Role r){
        Objects.requireNonNull(mask);Objects.requireNonNull(r);
        int w=mask.getWidth(),h=mask.getHeight();
        if(w<1||h<1||w>256||h>256)throw new IllegalArgumentException("unsupported pixel surface size");
        var s=STYLES.get(r.material());var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] alpha=new int[w*h];
        int count=0;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=y*w+x; alpha[i]=mask.getRGB(x,y)>>>24;
            if(alpha[i]>0)count++;
        }
        int[] palette=new int[s.levels()];for(int i=0;i<palette.length;i++)palette[i]=tone(r.rgb(),s,i);
        int rimBudget=count*s.rimPercent()/100,hiBudget=count*s.brightPercent()/100;
        int rim=0,hi=0; Set<Integer> used=new HashSet<>(); var crc=new CRC32();
        int phase=Math.floorMod((int)(r.seed()^(r.seed()>>>32)),7);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=y*w+x, v=0;
            if(alpha[i]!=0){
                int lx=r.light()==Light.UPPER_RIGHT?w-x-1:x;
                int u=(lx*16)/w,vv=(y*16)/h;
                boolean upper=at(alpha,w,h,x,y-1)==0;
                boolean lower=at(alpha,w,h,x,y+1)==0;
                boolean litSide=at(alpha,w,h,x+(r.light()==Light.UPPER_RIGHT?1:-1),y)==0;
                boolean offSide=at(alpha,w,h,x+(r.light()==Light.UPPER_RIGHT?-1:1),y)==0;
                int level=s.levels()/2;
                // Shared geometry: two large connected planes and a stepped transition.
                int foldLine=7+((vv+phase)/5)%3;
                int axis=r.light()==Light.UPPER_CENTER?Math.abs(2*u-15):u;
                if(axis<foldLine-1)level++;
                if(axis>=foldLine+2)level--;
                if(r.feature()==Feature.RECESS)level--;
                if(r.feature()==Feature.FOLD && axis==foldLine+1 && vv>2)level--;
                if((lower||offSide)&&!(upper&&litSide))level--;
                switch(s.detail()){
                    case BROAD_FOLD -> {if(vv>3&&axis<foldLine-2)level--; if(vv>4&&axis>=foldLine-1&&axis<=foldLine+1)level++;}
                    case STITCH -> {if(vv>2&&vv<14&&u==1&&((vv+phase)%5<=1))level++;}
                    case GRAIN -> {if(u>1&&u<14&&(u+phase)%6<=1&&vv>=3&&vv<=13)level--; }
                    case LAYERED_CHIP -> {if((vv+phase)/4%2==1&&u>7)level--; if(vv>8&&u<4)level++;}
                    case SMOOTH_RIM,HARD_RIM -> {
                        if((upper||litSide)&&vv<11&&s.rimPercent()>0&&rim<rimBudget){
                            level=s.levels()-2;rim++;
                            if((upper||r.feature()==Feature.BEVEL)&&u>=2&&u<=9&&hi<hiBudget){
                                level=s.levels()-1;hi++;
                            }
                        }
                    }
                }
                int limit=s.rimPercent()==0?s.levels()-1: s.levels()-3;
                if(!(s.rimPercent()>0&&level>=s.levels()-2))level=Math.min(limit,level);
                level=Math.max(0,Math.min(s.levels()-1,level));
                v=alpha[i]<<24|palette[level];
                used.add(v&0xffffff);
            }
            out.setRGB(x,y,v);crc.update(v>>>24);crc.update(v>>>16);crc.update(v>>>8);crc.update(v);
        }
        return new Result(out,count,rim,hi,used.size(),crc.getValue());
    }
    private static int at(int[] a,int w,int h,int x,int y){return x<0||y<0||x>=w||y>=h?0:a[y*w+x];}
    private static int clamp(int x){return Math.max(0,Math.min(255,x));}
    private static int tone(int rgb,Style s,int i){
        double k=(double)i/(s.levels()-1);
        double lift=(k-.48)*s.span();
        int r=clamp((int)Math.round((rgb>>>16&255)+lift+3*k));
        int g=clamp((int)Math.round((rgb>>>8&255)+lift));
        int b=clamp((int)Math.round((rgb&255)+lift-5*k+4*(1-k)));
        return r<<16|g<<8|b;
    }
}
