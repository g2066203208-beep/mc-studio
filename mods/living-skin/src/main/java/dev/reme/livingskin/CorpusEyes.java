package dev.reme.livingskin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reviewed corpus rules, exact normalized atlas/model identity only.
 * Pupil maps are explicit texel-to-backing pairs, NOT color thresholds.
 * A deferred/protected match blocks heuristic guesses; no original PNGs bundled. */
public final class CorpusEyes {
    private static final String ROOT="/assets/reme_livingskin/corpus/";
    public record Region(int x,int y,int w,int h,int lidX,int lidY,Map<Integer,Integer> pupils) {}
    public record Row(int index,String fingerprint,boolean slim,String status,List<Region> regions,String reason) {}
    private static final Map<String,Row> ROWS=load();
    private CorpusEyes(){}
    private static String key(String hash,boolean slim){return hash+"|"+slim;}
    public static Collection<Row> records(){return ROWS.values();}
    private static BufferedReader reader(String name)throws IOException{
        InputStream in=CorpusEyes.class.getResourceAsStream(ROOT+name);
        if(in==null)throw new IOException("Missing corpus resource: "+name);
        return new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
    }
    private static Map<String,Row> load(){
        Map<String,Row> rows=new LinkedHashMap<>();
        try(var manifest=reader("batches.txt")){
            for(String file;(file=manifest.readLine())!=null;){
                if(file.isBlank()||file.startsWith("#"))continue;
                if(!file.matches("batch-[0-9]+\\.tsv"))throw new IOException("invalid batch path");
                try(var in=reader(file)){
                    for(String line;(line=in.readLine())!=null;){
                        if(line.isBlank()||line.startsWith("#"))continue;
                        Row r=parse(line);
                        if(rows.putIfAbsent(key(r.fingerprint,r.slim),r)!=null)throw new IOException("duplicate fingerprint/model: "+r.index);
                    }
                }
            }
        }catch(IOException|IllegalArgumentException ex){throw new IllegalStateException("Invalid Living Skin corpus",ex);}
        return Collections.unmodifiableMap(rows);
    }
    public static Row parse(String line){
        String[] a=line.split("\\t",-1);
        if(a.length!=5||!a[1].matches("[0-9a-f]{64}")||!(a[2].equals("slim")||a[2].equals("wide")))throw new IllegalArgumentException("row");
        int index=Integer.parseInt(a[0]);if(index<0)throw new IllegalArgumentException("index");
        List<Region> regions=new ArrayList<>();
        if(a[3].equals("animate")){
            for(String def:a[4].split(";")){
                String[] r=def.split(":",-1);if(r.length!=2)throw new IllegalArgumentException("region");
                int[] n=Arrays.stream(r[0].split(",")).mapToInt(Integer::parseInt).toArray();
                if(n.length!=6)throw new IllegalArgumentException("coords");
                int size=n[2]*n[3];
                if(n[0]<0||n[1]<0||n[2]<1||n[3]<1||n[2]>16||n[3]>16||n[0]+n[2]>64||n[1]+n[3]>64||n[4]<0||n[4]>=64||n[5]<0||n[5]>=64)throw new IllegalArgumentException("bounds");
                Map<Integer,Integer> pupils=new LinkedHashMap<>();
                if(!r[1].isEmpty())for(String pp:r[1].split(",")){
                    String[] bits=pp.split("/");if(bits.length!=2)throw new IllegalArgumentException("pupil");
                    int i=Integer.parseInt(bits[0]),j=Integer.parseInt(bits[1]);
                    if(i<0||j<0||i>=size||j>=size||i==j||pupils.putIfAbsent(i,j)!=null)throw new IllegalArgumentException("pupil index");
                }
                if(pupils.values().stream().anyMatch(pupils::containsKey))throw new IllegalArgumentException("backing cannot itself be pupil");
                regions.add(new Region(n[0],n[1],n[2],n[3],n[4],n[5],Map.copyOf(pupils)));
            }
            if(regions.isEmpty()||regions.size()>24)throw new IllegalArgumentException("region count");
        }else if(!(a[3].equals("protect")||a[3].equals("defer"))||a[4].isBlank())throw new IllegalArgumentException("status");
        return new Row(index,a[1],a[2].equals("slim"),a[3],List.copyOf(regions),a[3].equals("animate")?"":a[4]);
    }
    public static AutoEyes.Plan lookup(int[] source,boolean slim,String fingerprint){
        Row row=ROWS.get(key(fingerprint,slim));
        return row==null?null:make(source,row);
    }
    public static AutoEyes.Plan make(int[] source,Row row){
        if(source.length!=4096)throw new IllegalArgumentException("atlas");
        String reason="corpus:"+row.status+":"+row.index;
        if(!row.status.equals("animate"))return new AutoEyes.Plan(reason,List.of());
        List<AutoEyes.Eye> eyes=new ArrayList<>();
        for(Region r:row.regions){
            AutoEyes.Eye e=region(source,row.slim,r);
            if(e==null||eyes.stream().anyMatch(a->ManualEyes.overlap(a,e)))return new AutoEyes.Plan("corpus:invalid:"+row.index,List.of());
            eyes.add(e);
        }
        return new AutoEyes.Plan(reason,List.copyOf(eyes));
    }
    private static boolean contains(SkinCore.Face f,int x,int y){return x>=f.x()&&y>=f.y()&&x<f.x()+f.w()&&y<f.y()+f.h();}
    private static AutoEyes.Eye region(int[] source,boolean slim,Region r){
        var f=SkinCore.faces(slim).stream().filter(a->contains(a,r.x,r.y)&&contains(a,r.x+r.w-1,r.y+r.h-1)&&contains(a,r.lidX,r.lidY)).findFirst().orElse(null);
        if(f==null)return null;
        int n=r.w*r.h;int[] open=new int[n],back=new int[n],pupil=new int[n],lid=new int[n];boolean[] mask=new boolean[n];boolean differs=false;
        int l=source[r.lidY*64+r.lidX];
        for(int i=0;i<n;i++){
            int c=source[(r.y+i/r.w)*64+r.x+i%r.w];
            if((c>>>24)!=255||(!f.outer()&&(l>>>24)!=255))return null;
            open[i]=back[i]=c;lid[i]=l;mask[i]=true;differs|=c!=l;
        }
        if(!differs)return null;
        for(var p:r.pupils.entrySet()){
            int i=p.getKey(),j=p.getValue();
            if(open[i]==open[j]||(open[j]>>>24)!=255)return null;
            pupil[i]=open[i];back[i]=open[j];
        }
        return new AutoEyes.Eye(r.x,r.y,new ContinuousEye.Patch(r.w,r.h,open,back,pupil,lid,mask),f.side().equals("back"));
    }
}
