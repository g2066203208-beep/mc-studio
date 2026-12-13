import dev.realwalkers.statue.GodBoneBlueprint;
import dev.realwalkers.statue.ProxyStatueRoster;
import java.util.HashSet;
import java.util.List;

/** Standalone geometry and roster assertions; needs no Minecraft or world. */
public class GodBoneBlueprintCheck {
    private static void ok(boolean result) { if (!result) throw new AssertionError(); }

    private static void refuse(List<String> lines) {
        try { ProxyStatueRoster.decode(lines); } catch (IllegalArgumentException ex) { return; }
        throw new AssertionError("Unsafe roster accepted");
    }

    public static void main(String[] args) {
        for (boolean slim : new boolean[]{false,true}) {
            var body = GodBoneBlueprint.cells(slim);
            ok(body.size() == (slim ? 1568 : 1664));
            ok(new HashSet<>(body).size() == body.size());
            ok(body.stream().mapToInt(GodBoneBlueprint.Voxel::y).min().orElseThrow() == 0);
            ok(body.stream().mapToInt(GodBoneBlueprint.Voxel::y).max().orElseThrow() == 31);
            for (int yaw : new int[]{0,90,180,270}) {
                var turned = body.stream().map(p -> GodBoneBlueprint.rotate(p,yaw)).toList();
                ok(new HashSet<>(turned).size() == body.size());
                for (var v : turned) ok(Math.abs(v.x()+.5) <= 7.5 && Math.abs(v.z()+.5) <= 7.5);
            }
        }
        String a = "one\t11111111-2222-4333-8444-555555555555\tAlpha\t0\t100\t0\t0\twide";
        String b = "one\t11111111-2222-4333-8444-555555555556\tBravo\t20\t100\t0\t90\tslim";
        var pair = ProxyStatueRoster.decode(List.of(a,b));
        ok(pair.size() == 2 && !pair.get(0).statueId().equals(pair.get(1).statueId()));
        ok(ProxyStatueRoster.decode(List.of(a.replace("Alpha","NewName"))).getFirst().statueId().equals(pair.getFirst().statueId()));
        refuse(List.of(a,a));
        refuse(List.of(a,b.replace("\t20\t","\t1\t")));
        refuse(List.of(a.replace("wide","unknown")));
        refuse(List.of(a.replace("\t0\twide","\t45\twide")));
        System.out.println("God Bone: exact 32-block wide/slim voxels, four facings, independent proxy UUIDs, overlap and bad roster rejection pass.");
    }
}
