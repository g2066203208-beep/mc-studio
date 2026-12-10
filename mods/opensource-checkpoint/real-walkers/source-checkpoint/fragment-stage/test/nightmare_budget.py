from pathlib import Path
p=(Path(__file__).resolve().parent.parent / 'src/dev/realwalkers/NightmareModel.java').read_text()
q=p[p.index('    private record Face'):p.index('    NightmareModel(')]
q+='\n'+p[p.index('    private static int band('):p.index('    private float shiftY(')]
q+='''int[][] dims;
 public static void main(String[] args){
   var m=new Budget();
   for(int arm:new int[]{4,3}){
    m.dims=new int[][]{{8,8,8,-4,-8,0,0,32,0},{8,12,4,-4,0,16,16,16,32},{arm,12,4,arm==3?-2:-3,-2,40,16,40,32},{arm,12,4,-1,-2,32,48,48,48},{4,12,4,-2,0,0,16,0,32},{4,12,4,-2,0,16,48,0,48}};
    int maxSkin=0,maxCap=0;var samples=new HashSet<String>();long start=System.nanoTime();
    for(int i=0;i<512;i++){
     var x=m.bake(new UUID(0,i));int c=0,d=0;for(var a:x.surface)for(var b:a)c+=b.size();for(var b:x.caps)d+=b.size();
     if(c<72 ||c>400||d<=10||d>=220)throw new AssertionError(c+"/"+d);
     if(i%64==0){var y=m.bake(new UUID(0,i));for(int b=0;b<6;b++)for(int l=0;l<2;l++){var first=x.surface[b][l];var second=y.surface[b][l];if(first.size()!=second.size())throw new AssertionError();for(int k=0;k<first.size();k++)if(!Arrays.equals(first.get(k).p,second.get(k).p))throw new AssertionError();}}
     maxSkin=Math.max(maxSkin,c);maxCap=Math.max(maxCap,d);samples.add(c+":"+d);
    }
    System.out.printf("%dpx arms: 512 seeds; max %d skin + %d cut quads; %.2f ms mean cold bake (fixture); %d quad-count variants%n",arm,maxSkin,maxCap,(System.nanoTime()-start)/512e6,samples.size());
   }
 }
'''
Path('/tmp/Budget.java').write_text('import java.util.*; public class Budget {\n'+q+'\n}')
