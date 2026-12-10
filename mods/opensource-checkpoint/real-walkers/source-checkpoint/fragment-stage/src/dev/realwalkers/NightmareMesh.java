package dev.realwalkers;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** Direct Blender-authored voxel geometry, quad-merged offline (RWM1). */
final class NightmareMesh {
    record Batch(int bone,int material,int hand,int fragment,int link, int n, float[] quads){}
    static final NightmareMesh WIDE=load("steve"), SLIM=load("alex");
    final List<Batch> skin;
    private final List<List<Batch>> shadowsByLod;
    private NightmareMesh(List<Batch> skin,List<Batch> shadows){
        this.skin=List.copyOf(skin);
        var levels=new ArrayList<List<Batch>>(3);
        for(int lod=0;lod<3;lod++){
            var kept=new ArrayList<Batch>(shadows.size());
            for(var batch:shadows)if(visibleAtLod(batch,lod))kept.add(batch);
            levels.add(List.copyOf(kept));
        }
        shadowsByLod=List.copyOf(levels);
    }
    List<Batch> shadows(int lod){return shadowsByLod.get(lod);}
    private static boolean visibleAtLod(Batch batch,int lod){
        return switch(batch.material()){
            case 2 -> lod==0;
            case 3 -> lod!=2||batch.hand()==1||batch.hand()==2;
            case 6 -> lod<2&&(batch.link()&1)!=0&&(lod==0||batch.link()==1||batch.link()==7);
            default -> true;
        };
    }
    private static NightmareMesh load(String file){
        String path="/assets/realwalkers/models/nightmare/"+file+".rwm";
        var data=NightmareMesh.class.getResourceAsStream(path);
        if(data==null)throw new IllegalStateException("Missing exported Blender asset "+path);
        try(var in=new DataInputStream(new BufferedInputStream(data))){
            if(in.readInt()!=0x52574D31)throw new IOException("Bad model header");
            int batches=in.readInt(),total=0;
            if(batches<1||batches>180)throw new IOException("Bad batch limit");
            var skin=new ArrayList<Batch>();var shadows=new ArrayList<Batch>();
            for(int i=0;i<batches;i++){
                int bone=in.readUnsignedByte(),mat=in.readUnsignedByte(),hand=in.readUnsignedByte(),fragment=in.readUnsignedByte(),link=in.readUnsignedByte();
                int n=in.readUnsignedShort();total+=n;
                if(bone>5||mat>6||total>2600||n==0||link>9)throw new IOException("Model over budget");
                float[] q=new float[n*23];
                for(int p=0;p<q.length;p+=23){
                    for(int k=0;k<3;k++)q[p+k]=in.readByte()/127f;
                    for(int v=0;v<4;v++){
                        int x=p+3+v*5;
                        for(int k=0;k<3;k++)q[x+k]=in.readShort()/2048f;
                        for(int k=3;k<5;k++)q[x+k]=in.readUnsignedShort()/65535f;
                    }
                }
                var b=new Batch(bone,mat,hand,fragment,link,n,q);
                if(mat<2)skin.add(b);else shadows.add(b);
            }
            if(in.read()!=-1)throw new IOException("Trailing bytes");
            return new NightmareMesh(skin,shadows);
        }catch(IOException e){throw new IllegalStateException("Invalid Blender asset "+path,e);}
    }
}
