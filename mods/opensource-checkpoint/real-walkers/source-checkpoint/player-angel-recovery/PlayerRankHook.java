import java.nio.file.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Postprocessor for AngelWingsLayer.class; preserves every other root/halo edit. */
public final class PlayerRankHook {
    public static void main(String[] args)throws Exception{
        Path path=Path.of(args[0]);
        ClassNode root=new ClassNode();
        new ClassReader(Files.readAllBytes(path)).accept(root,0);
        int count=0;
        for(MethodNode m:root.methods){
            if(!m.name.equals("render"))continue;
            for(var i:m.instructions.toArray()){
                if(!(i instanceof MethodInsnNode invoke)||!invoke.owner.equals("angelgate/Gate")||
                   !invoke.name.equals("angel")||!invoke.desc.equals("(Lnet/minecraft/world/entity/player/Player;)Z"))continue;
                var conditional=invoke.getNext();
                var defaultRank=conditional.getNext();
                if(conditional.getOpcode()!=Opcodes.IFEQ||defaultRank.getOpcode()!=Opcodes.ICONST_2||
                   defaultRank.getNext().getOpcode()!=Opcodes.GOTO)throw new IllegalStateException("unexpected player rank bytecode");
                invoke.owner="dev/realwalkers/AngelPlayerRanks";
                invoke.name="wings";
                invoke.desc="(Lnet/minecraft/world/entity/player/Player;)I";
                m.instructions.remove(conditional);
                m.instructions.remove(defaultRank);
                count++;
            }
        }
        if(count!=1)throw new IllegalStateException("expected one legacy hard-coded player rank; found "+count);
        var out=new ClassWriter(0);root.accept(out);
        Files.write(path,out.toByteArray());
    }
}
