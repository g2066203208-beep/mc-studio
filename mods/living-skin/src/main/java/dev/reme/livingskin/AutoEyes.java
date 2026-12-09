package dev.reme.livingskin;
import java.util.*;
import java.security.MessageDigest;

/** High-precision, intentionally low-recall detector. Exact pilot annotations win over heuristics. */
public final class AutoEyes {
    public record Eye(int x,int y,ContinuousEye.Patch patch,boolean reverse) {}
    public record Plan(String reason,List<Eye> eyes) {}
    private record Known(String id,boolean slim,int[][] rects) {}
    private static final Map<String,Known> KNOWN=Map.ofEntries(
        Map.entry("29bc863688af3c2b874b7fef49a64a20133fe5d1a3968e22d186e1bff43c4377",new Known("1700",false,new int[][]{{9,12,2,1,9,11},{13,12,2,1,13,11}})),
        Map.entry("0aa46366a6f6b931d20a6c49e21fac7de4852993ecc5206e5653b303ba6736f2",new Known("1078",true,new int[][]{{9,14,2,1,11,13},{13,14,2,1,12,14}})),
        Map.entry("4b74568700dfda1ed8a4d8e5e70d923a9aaf566cc75cf597ce92ab7ad143bbd1",new Known("0017",true,new int[][]{{9,14,2,1,11,14}})),
        Map.entry("c2b8d345e0da9dc96e44819f805829ed3039a20f4996f3577349f4ff5ad1d544",new Known("0668",true,new int[][]{{41,11,2,1,40,11},{45,11,2,1,44,11}})),
        Map.entry("cf94b86063b5d072f56772d901cf95766dfbdcef22cb6844c6dfd3b431c3733f",new Known("0135",true,new int[][]{{8,12,3,1,8,11},{13,12,3,1,15,11}})),
        Map.entry("7624e1928d91cdf717fc251a918d0eaf105a4577212e4875fc7e6fa8538a4227",new Known("1886",false,new int[][]{{8,13,3,1,8,14},{13,13,3,1,15,14}})),
        Map.entry("7157885b3f10abcd9077ec7fe6f4f09f3deadb9066a991af7aa1d8c53d4fbe2a",new Known("0284",true,new int[][]{{9,12,2,1,9,11},{13,12,2,1,13,11}})),
        Map.entry("9863694167938f1d78f236364897cb9d1edabd4f40842cc3853f6059c50701cd",new Known("0456",true,new int[][]{{9,9,3,1,8,9},{12,11,3,1,11,11},{9,13,3,1,8,13}})),
        Map.entry("af959c224b369a4ba3693d4b6bbfb8d7be9cda0a3830038a0ffd13f029dbb0e0",new Known("2500",false,new int[][]{{42,12,1,2,41,12},{45,12,1,2,44,12}})),
        Map.entry("3825c6ab84bfdede5f97a4737b00ef2c637aa7cba70279a3dd7f5fd23081c177",new Known("0535",true,new int[][]{{10,11,4,3,11,10}})),
        Map.entry("8a7de4115d25bb8a4506ecd2ed5d868f700e2f75187a7964f8ed96c51f282a91",new Known("2002",false,new int[][]{{10,10,4,4,10,9},{42,11,1,2,40,11},{45,11,1,2,47,11},{43,13,2,1,40,11}})),
        Map.entry("bd609cfaab52e5ba89b67b4a16c65111b0cc18b5bd28f1b84fe3e06858c94a20",new Known("1730",false,new int[][]{{25,12,2,1,25,11},{29,12,2,1,29,11}})),
        Map.entry("b568eecf360b1a38e9ce4abdec9d76e5e4b8724b881c29d1fb524968e105a4d4",new Known("1753",false,new int[][]{{5,26,2,2,5,24},{21,58,2,2,21,60}})),
        Map.entry("63d45f138578f44fc00d27e5c04a482743d70ad67da7596f1433cc5f99faa937",new Known("2606",false,new int[][]{{10,10,2,1,10,9},{13,10,2,1,13,9},{21,24,2,1,21,23},{25,24,2,1,25,23},{21,40,2,1,20,40},{25,40,2,1,24,40}})),
        Map.entry("96204879977730a1d1e54135ab66c4f8a601e06abecc996c64fd8fb9154dc071",new Known("2919",false,new int[][]{{10,10,1,2,9,10},{13,10,1,2,12,10},{26,10,1,2,25,10},{29,10,1,2,28,10}})),
        Map.entry("5a4bd96033a59e72feb305a8065966599cd59dc138b606044768ca9b6ff4ab10",new Known("2089",false,new int[][]{{42,2,1,1,41,2},{45,2,1,1,44,2},{42,11,1,2,41,11},{45,11,1,2,44,11}})),
        Map.entry("19023d28599f30469654e9ecd00c1b0d709e2911b298e209e02f66e2196f88eb",new Known("1397",true,new int[][]{})),
        Map.entry("7bbf359d5fc1a07f2706db6285dc20741d82b62330f1ab8a363aa59a04f990fe",new Known("2983",false,new int[][]{}))
    );
    private AutoEyes(){}
    public static String fingerprint(int[] pixels){
        if(pixels.length!=4096)throw new IllegalArgumentException("skin dimensions");
        try{
            var md=MessageDigest.getInstance("SHA-256");
            for(int i=0;i<pixels.length;i++){
                int x=i%64,y=i/64,c=pixels[i];
                // Same opaque rectangles as vanilla legacy-skin conversion; leave overlay alpha intact.
                if((y<16&&x<32)||(y>=16&&y<32)||(y>=48&&x>=16&&x<48))c|=0xff000000;
                md.update((byte)(c>>>24));md.update((byte)(c>>>16));md.update((byte)(c>>>8));md.update((byte)c);
            }
            return HexFormat.of().formatHex(md.digest());
        }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static int at(int[] a,int x,int y){return a[y*64+x];}
    private static boolean opaque(int c){return (c>>>24)==255;}
    private static int lum(int c){return (int)(.2126*((c>>>16)&255)+.7152*((c>>>8)&255)+.0722*(c&255));}
    private static int range(int c){int r=(c>>>16)&255,g=(c>>>8)&255,b=c&255;return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));}
    private static boolean white(int c){return opaque(c)&&lum(c)>=190&&range(c)<=48;}
    private static int dist(int a,int b){return Math.abs((a>>>16&255)-(b>>>16&255))+Math.abs((a>>>8&255)-(b>>>8&255))+Math.abs((a&255)-(b&255));}
    private static boolean iris(int c){return opaque(c)&&!white(c)&&lum(c)<165;}
    public static Plan plan(int[] source,boolean slim){
        String hash=fingerprint(source);
        Plan reviewed=CorpusEyes.lookup(source,slim,hash);
        if(reviewed!=null)return reviewed;
        Known k=KNOWN.get(hash);
        if(k!=null&&k.slim==slim){
            if(k.rects.length==0)return new Plan("protected:"+k.id,List.of());
            var eyes=new ArrayList<Eye>();
            for(int[] r:k.rects){
                Eye e=make(source,slim,r,k.id);if(e!=null)eyes.add(e);
            }
            return new Plan("exact:"+k.id,List.copyOf(eyes));
        }
        // Only unoccluded, mirrored two-texel eyes on front of head. Color alone never qualifies.
        // Other eye layouts must be reviewed/annotated; no guessing body motifs.
        List<List<Eye>> candidates=new ArrayList<>();
        for(int y=11;y<=14;y++){
            int a=at(source,9,y),b=at(source,10,y),c=at(source,13,y),d=at(source,14,y);
            if(!((white(a)&&iris(b)&&iris(c)&&white(d))||(iris(a)&&white(b)&&white(c)&&iris(d))))continue;
            if(dist(white(a)?a:b,white(c)?c:d)>65)continue;
            boolean clean=true;
            for(int x=9;x<=14;x++)if((at(source,x+32,y)>>>24)!=0)clean=false;
            if(!clean)continue;
            // Lid paint must be supported by local surrounding skin, not by a global skin-color threshold.
            int l=at(source,9,y-1),r=at(source,13,y-1);
            if(!opaque(l)||!opaque(r)||white(l)||white(r)||dist(l,r)>100||dist(l,at(source,8,y))>105||dist(r,at(source,15,y))>105||
               dist(l,at(source,11,y))>120||dist(r,at(source,12,y))>120||
               dist(l,at(source,9,y+1))>120||dist(r,at(source,14,y+1))>120)continue;
            // Corpus audit: an iris must be distinguishable from the adjacent background.
            if(dist(white(a)?b:a,l)<=65||dist(white(c)?d:c,r)<=65)continue;
            Eye e1=make(source,slim,new int[]{9,y,2,1,9,y-1},"pair"),e2=make(source,slim,new int[]{13,y,2,1,13,y-1},"pair");
            if(e1!=null&&e2!=null)candidates.add(List.of(e1,e2));
        }
        return candidates.size()==1?new Plan("heuristic:mirrored-pair",candidates.getFirst()):new Plan("unresolved",List.of());
    }
    private static Eye make(int[] source,boolean slim,int[] r,String id){
        int x=r[0],y=r[1],w=r[2],h=r[3],n=w*h;
        var face=SkinCore.faces(slim).stream().filter(f->x>=f.x()&&y>=f.y()&&x+w<=f.x()+f.w()&&y+h<=f.y()+f.h()).findFirst().orElse(null);
        if(face==null)return null;
        int[] open=new int[n],back=new int[n],pupil=new int[n],lid=new int[n];boolean[] aperture=new boolean[n];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int k=j*w+i;open[k]=back[k]=at(source,x+i,y+j);
            lid[k]=at(source,r[4],r[5]);aperture[k]=true;
            if(!face.outer()&&(open[k]>>>24)!=(lid[k]>>>24))return null;
        }
        if(w==2&&h==1&&(id.equals("pair")||id.equals("1700")||id.equals("1730"))){
            int pi=white(open[0])&&iris(open[1])?1:white(open[1])&&iris(open[0])?0:-1;
            if(pi>=0){pupil[pi]=open[pi];back[pi]=open[1-pi];}
        }
        if(w==4&&(id.equals("0535")||id.equals("2002"))){
            int yy=id.equals("0535")?0:1;
            for(int j=yy;j<yy+2;j++)for(int i=1;i<3;i++){
                int k=j*w+i;pupil[k]=open[k];back[k]=open[j*w];
            }
        }
        return new Eye(x,y,new ContinuousEye.Patch(w,h,open,back,pupil,lid,aperture),face.side().equals("back"));
    }
    public static int[] upscale(int[] source,int scale){
        int side=64*scale;int[] result=new int[side*side];
        for(int y=0;y<side;y++)for(int x=0;x<side;x++)result[y*side+x]=source[(y/scale)*64+x/scale];
        return result;
    }
    public static boolean paint(int[] atlas,int scale,Eye e,ContinuousEye.Pose pose){
        int w=e.patch.width()*scale,h=e.patch.height()*scale,side=64*scale;
        int[] region=ContinuousEye.render(e.patch,pose,scale);
        boolean changed=false;
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int dst=(e.y*scale+j)*side+e.x*scale+i,c=region[j*w+i];
            if(atlas[dst]!=c){atlas[dst]=c;changed=true;}
        }
        return changed;
    }
}
