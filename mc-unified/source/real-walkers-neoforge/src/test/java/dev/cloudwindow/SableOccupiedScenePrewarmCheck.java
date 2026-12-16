package dev.cloudwindow;

import java.nio.file.Path;
import java.util.UUID;
import java.util.jar.JarFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public final class SableOccupiedScenePrewarmCheck {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static ClassNode read(JarFile jar,String name)throws Exception{
        var result=new ClassNode();
        try(var stream=jar.getInputStream(jar.getJarEntry(name+".class"))){new ClassReader(stream).accept(result,0);}
        return result;
    }
    public static void main(String[] inputs)throws Exception{
        try(var jar=new JarFile(Path.of(inputs[0]).toFile())){
            var n=read(jar,"dev/cloudwindow/NativeCloud");
            String ready="Ldev/cloudwindow/ScenePackets$Ready;";
            var callback=n.methods.stream().filter(m->m.name.equals("acceptSceneReady")).findFirst().orElseThrow();
            check(callback.desc.equals("(Lnet/neoforged/neoforge/network/handling/IPayloadContext;"+ready+")V"),"stable ready handler ABI");
            check(java.util.Arrays.stream(callback.instructions.toArray()).anyMatch(ins->
                ins instanceof MethodInsnNode m&&m.owner.equals("dev/cloudwindow/SableOccupiedScenePrewarm")&&m.name.equals("acknowledge")),
                "stable handler dispatches occupied ACK");
            var scene=read(jar,"dev/cloudwindow/SceneClient");
            var prepare=scene.methods.stream().filter(m->m.name.equals("prepareFrame")).findFirst().orElseThrow();
            int meshReady=-1,send=-1;
            for(int i=0;i<prepare.instructions.size();i++)if(prepare.instructions.get(i) instanceof MethodInsnNode action){
                if(action.name.equals("modelReady")&&send<0)meshReady=i;
                if(action.name.equals("sendToServer")&&send<0)send=i;
            }
            check(meshReady>=0&&send>meshReady,"renderer checks built mesh before ACK");
            var mixin=read(jar,"dev/realwalkers/mixin/PreparedPortalRespawnMixin");
            check(mixin.methods.stream().anyMatch(m->m.name.contains("makeRespawnLevel")),"runtime view-radius aware adoption mixin is bundled");
        }
        var a=new SableOccupiedScenePrewarm.Address(1,1);
        check(a.chunkX(0)==1&&a.chunkZ(0)==1&&a.chunkX(1)==2&&a.chunkZ(1)==1
            &&a.chunkX(2)==1&&a.chunkZ(2)==2&&a.chunkX(3)==2&&a.chunkZ(3)==2,"ordered exact 2x2");
        check(a.contains(16,16)&&a.contains(47.999,47.999)&&!a.contains(48,16)&&!a.contains(Double.NaN,16),"arrival bounds");
        var id=UUID.randomUUID();
        check(!SableOccupiedScenePrewarm.ackMatches(id,id,3)&&SableOccupiedScenePrewarm.ackMatches(id,id,4)
            &&!SableOccupiedScenePrewarm.ackMatches(id,UUID.randomUUID(),4),"early and unrelated ACKs refused");
        System.out.println("SableOccupiedScenePrewarmCheck: stable real packet ABI, mesh-before-ack, bounded arrival, and gate token checks passed.");
    }
}
