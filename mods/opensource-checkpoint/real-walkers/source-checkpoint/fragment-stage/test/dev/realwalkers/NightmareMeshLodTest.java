package dev.realwalkers;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

public final class NightmareMeshLodTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static int count(List<NightmareMesh.Batch> batches){
        return batches.stream().mapToInt(NightmareMesh.Batch::n).sum();
    }
    private static void test(String name,NightmareMesh mesh){
        var near=mesh.shadows(0);
        var mid=mesh.shadows(1);
        var far=mesh.shadows(2);
        var skinBones=mesh.skin.stream().map(NightmareMesh.Batch::bone).collect(Collectors.toSet());
        check(skinBones.size()==6,name+" lost a body part");
        check(near.stream().anyMatch(b->b.material()==3&&b.bone()==0),name+" lost the head grip");
        check(near.stream().noneMatch(b->b.material()==6&&(b.link()&1)==0),name+" drew hidden links");
        check(new HashSet<>(near).containsAll(mid)&&new HashSet<>(mid).containsAll(far),name+" LOD introduced geometry");
        check(mid.stream().noneMatch(b->b.material()==2||b.material()==6&&b.link()!=1&&b.link()!=7),name+" middle-distance links");
        check(far.stream().noneMatch(b->b.material()==2||b.material()==6||b.material()==3&&b.hand()!=1&&b.hand()!=2),name+" far-distance details");
        check(far.stream().anyMatch(b->b.material()==3),name+" lost distant shadow hands");
        check(count(near)>=count(mid)&&count(mid)>=count(far)&&count(near)>count(far),name+" did not reduce render cost by distance");
        check(count(mesh.skin)+count(near)<=2600,name+" exceeded geometry cap");
        System.out.printf("%s skin=%d shadow quads near=%d mid=%d far=%d%n",name,count(mesh.skin),count(near),count(mid),count(far));
    }
    public static void main(String[] args){
        test("Steve",NightmareMesh.WIDE);
        test("Alex",NightmareMesh.SLIM);
    }
}
