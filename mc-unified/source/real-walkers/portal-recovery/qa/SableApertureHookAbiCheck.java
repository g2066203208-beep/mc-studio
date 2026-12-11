package dev.cloudwindow;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.nio.file.Path;
import java.util.jar.JarFile;

/** Offline selectors check against the actual package used by the portal, not reconstructed names. */
public final class SableApertureHookAbiCheck {
    private static void check(boolean condition,String why){
        if(!condition)throw new AssertionError(why);
    }
    private static ClassNode read(JarFile jar,String owner)throws Exception{
        var result=new ClassNode();
        try(var bytes=jar.getInputStream(jar.getJarEntry(owner+".class"))){
            new ClassReader(bytes).accept(result,0);
        }
        return result;
    }
    public static void main(String[] args)throws Exception{
        try(var portal=new JarFile(Path.of(args[0]).toFile());var sable=new JarFile(Path.of(args[1]).toFile())){
            var preview=read(portal,"dev/cloudwindow/PreviewClient");
            var detached=read(portal,"dev/cloudwindow/DetachedDestination");
            var dispatcher=read(sable,"dev/ryanhcode/sable/sublevel/render/dispatcher/VanillaSubLevelRenderDispatcher");
            check(preview.fields.stream().anyMatch(f->f.name.equals("current")&&f.desc.equals("Ldev/cloudwindow/Preview;")),"active preview ABI");
            String ev="Lnet/neoforged/neoforge/client/event/RenderLevelStageEvent;";
            String dda="("+ev+"DDD)V";
            check(detached.methods.stream().filter(m->m.name.equals("draw")&&m.desc.equals(dda)).count()==1,"detached target method");
            var aperture=preview.methods.stream().filter(m->m.name.equals("drawRealAperture")&&m.desc.equals("("+ev
                +"Lnet/minecraft/client/Minecraft;Ldev/cloudwindow/DetachedDestination;Ldev/cloudwindow/WindowGeometry$Opening;"
                +"Ldev/cloudwindow/WindowGeometry$V;Ldev/cloudwindow/WindowGeometry$V;Ldev/cloudwindow/Preview;)Z")).findFirst().orElseThrow();
            int stencilSet=-1,firstClearAfter=-1,draw=-1;
            for(int i=0;i<aperture.instructions.size();i++){
                if(!(aperture.instructions.get(i) instanceof MethodInsnNode m))continue;
                if(m.owner.equals("org/lwjgl/opengl/GL11")&&m.name.equals("glStencilFunc")&&draw==-1)stencilSet=i;
                if(m.owner.equals(detached.name)&&m.name.equals("draw")&&m.desc.equals(dda))draw=i;
                if(m.owner.equals("org/lwjgl/opengl/GL11")&&m.name.equals("glClear")&&draw!=-1&&firstClearAfter==-1)firstClearAfter=i;
            }
            check(stencilSet>=0&&stencilSet<draw&&draw<firstClearAfter,"target draw is inside existing stencil");
            String section="(Ljava/lang/Iterable;Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/ShaderInstance;DDD"
                +"Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;F)V";
            check(dispatcher.methods.stream().filter(m->m.name.equals("renderSectionLayer")&&m.desc.equals(section)).count()==1,"vanilla native entry point");
            var dx=new ShipPortalSpan.V(17,-192,2);
            check(SableApertureRenderStaging.sameTranslation(dx,17,-192,2),"terrain mapping preserved");
            check(!SableApertureRenderStaging.sameTranslation(dx,-17,192,-2),"wrong-world inverse rejected");
            System.out.println("SableApertureHookAbiCheck: exact installed/candidate frame selectors verified; detached draw is inside the original stencil scope; opposite and mismatched offsets rejected.");
        }
    }
}
