package dev.reme.livingskin;
import java.util.*;
/** User annotations: inclusive rectangles on exactly one UV face. No network or file changes to skin. */
public final class ManualEyes {
    public record Mark(int x,int y,int w,int h,int lid,int pupil,int backing) {
        public String encode(){return x+","+y+","+w+","+h+","+lid+","+pupil+","+backing;}
    }
    public static List<Mark> parse(String s){
        List<Mark> out=new ArrayList<>();
        if(s==null||s.isBlank())return out;
        for(String item:s.split(";")){
            if(out.size()>=24)break;
            try{String[] a=item.split(",");if(a.length!=7)continue;int[] n=Arrays.stream(a).mapToInt(Integer::parseInt).toArray();
                out.add(new Mark(n[0],n[1],n[2],n[3],n[4],n[5],n[6]));
            }catch(IllegalArgumentException ignored){}
        }
        return out;
    }
    public static String encode(List<Mark> marks){return String.join(";",marks.stream().map(Mark::encode).toList());}
    private static boolean inside(SkinCore.Face f,int i){return i>=0&&i<4096&&i%64>=f.x()&&i%64<f.x()+f.w()&&i/64>=f.y()&&i/64<f.y()+f.h();}
    public static AutoEyes.Eye make(int[] src,boolean slim,Mark m){
        if(src.length!=4096||m.x<0||m.y<0||m.x>=64||m.y>=64||m.w<1||m.h<1||m.w>16||m.h>16||m.x+m.w>64||m.y+m.h>64)return null;
        var face=SkinCore.faces(slim).stream().filter(f->m.x>=f.x()&&m.y>=f.y()&&m.x+m.w<=f.x()+f.w()&&m.y+m.h<=f.y()+f.h()).findFirst().orElse(null);
        if(face==null||!inside(face,m.lid))return null;
        boolean has=m.pupil>=0;
        if(has&&(!inside(face,m.pupil)||!inside(face,m.backing)||m.pupil%64<m.x||m.pupil%64>=m.x+m.w||m.pupil/64<m.y||m.pupil/64>=m.y+m.h||src[m.pupil]==src[m.backing]||(src[m.pupil]>>>24)!=255||(src[m.backing]>>>24)!=255))return null;
        int n=m.w*m.h;int[] open=new int[n],back=new int[n],pupil=new int[n],lid=new int[n];boolean[] mask=new boolean[n];
        for(int y=0;y<m.h;y++)for(int x=0;x<m.w;x++){
            int i=y*m.w+x,c=src[(m.y+y)*64+m.x+x];open[i]=back[i]=c;lid[i]=src[m.lid];
            if(!face.outer()&&(c>>>24)!=(lid[i]>>>24))return null;
            mask[i]=(c>>>24)>0;
            if(has&&c==src[m.pupil]){pupil[i]=c;back[i]=src[m.backing];}
        }
        if(!Arrays.stream(open).anyMatch(c->(c>>>24)>0))return null;
        return new AutoEyes.Eye(m.x,m.y,new ContinuousEye.Patch(m.w,m.h,open,back,pupil,lid,mask),face.side().equals("back"));
    }
    public static boolean overlap(AutoEyes.Eye a,AutoEyes.Eye b){
        return a.x()<b.x()+b.patch().width()&&b.x()<a.x()+a.patch().width()&&a.y()<b.y()+b.patch().height()&&b.y()<a.y()+a.patch().height();
    }
    public static AutoEyes.Plan apply(int[] src,boolean slim,AutoEyes.Plan base,List<Mark> marks){
        List<AutoEyes.Eye> list=new ArrayList<>(base.eyes());
        for(Mark m:marks){var e=make(src,slim,m);if(e==null)continue;list.removeIf(a->overlap(a,e));list.add(e);}
        return new AutoEyes.Plan(base.reason()+(marks.isEmpty()?"":"+manual"),List.copyOf(list));
    }
}
