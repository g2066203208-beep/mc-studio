import org.objectweb.asm.*;
import java.nio.file.*;
import java.util.zip.*;

final class UndeadHook implements Opcodes {
    public static void main(String[] args) throws Exception {
        try(var zip=new ZipFile(args[0])){
            patch(zip,Path.of(args[1]),"Walker",true);
            patch(zip,Path.of(args[1]),"WalkerClient$Renderer",false);
        }
    }
    private static void patch(ZipFile zip,Path out,String name,boolean server)throws Exception{
        String full="dev/realwalkers/"+name+".class";
        var r=new ClassReader(zip.getInputStream(zip.getEntry(full)));
        var w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);
        int[] changed={0,0};
        r.accept(new ClassVisitor(ASM9,w){
            @Override public MethodVisitor visitMethod(int acc,String n,String d,String sig,String[] ex){
                var m=super.visitMethod(acc,n,d,sig,ex);
                if(server&&n.equals("refreshSpecies")&&d.equals("()V"))
                    return new MethodVisitor(ASM9,m){
                        @Override public void visitInsn(int op){if(op==ICONST_4){super.visitIntInsn(BIPUSH,6);changed[0]++;}else super.visitInsn(op);}
                    };
                if(!server&&n.equals("render")&&d.startsWith("(Ldev/realwalkers/Walker;FF")){
                    return new MethodVisitor(ASM9,m){
                        @Override public void visitCode(){
                            super.visitCode();
                            var legacy=new Label();
                            super.visitVarInsn(ALOAD,0);
                            super.visitFieldInsn(GETFIELD,"dev/realwalkers/WalkerClient$Renderer","context",
                                "Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;");
                            super.visitVarInsn(ALOAD,1);super.visitVarInsn(FLOAD,2);super.visitVarInsn(FLOAD,3);
                            super.visitVarInsn(ALOAD,4);super.visitVarInsn(ALOAD,5);super.visitVarInsn(ILOAD,6);
                            super.visitMethodInsn(INVOKESTATIC,"dev/realwalkers/UndeadSix","render",
                                "(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;Ldev/realwalkers/Walker;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)Z",false);
                            super.visitJumpInsn(IFEQ,legacy);
                            super.visitInsn(RETURN);
                            super.visitLabel(legacy);
                            super.visitFrame(F_SAME,0,null,0,null);
                        }
                        @Override public void visitInsn(int op){
                            if(op==ICONST_4&&changed[0]==0){super.visitInsn(ICONST_2);changed[0]++;}else super.visitInsn(op);
                        }
                        @Override public void visitJumpInsn(int op,Label l){
                            if(op==IF_ICMPLT&&changed[1]==0){super.visitJumpInsn(IF_ICMPNE,l);changed[1]++;}else super.visitJumpInsn(op,l);
                        }
                    };
                }
                return m;
            }
        },0);
        if(changed[0]!=1||(!server&&changed[1]!=1))throw new IllegalStateException("unexpected base bytecode "+name);
        var path=out.resolve(full);Files.createDirectories(path.getParent());Files.write(path,w.toByteArray());
    }
}
