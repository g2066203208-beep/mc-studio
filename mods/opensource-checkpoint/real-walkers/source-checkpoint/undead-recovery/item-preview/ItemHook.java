import org.objectweb.asm.*;
import java.nio.file.*;
import java.util.zip.*;
final class ItemHook implements Opcodes {
 public static void main(String[] a)throws Exception{
  String n="dev/realwalkers/Walkers.class";
  try(var z=new ZipFile(a[0])){
   var r=new ClassReader(z.getInputStream(z.getEntry(n)));var w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);
   int[] count={0};
   r.accept(new ClassVisitor(ASM9,w){
    @Override public MethodVisitor visitMethod(int ac,String name,String desc,String sig,String[] ex){
     var m=super.visitMethod(ac,name,desc,sig,ex);
     if(!name.equals("<init>")||!desc.equals("(Lnet/neoforged/bus/api/IEventBus;)V"))return m;
     return new MethodVisitor(ASM9,m){
      @Override public void visitMethodInsn(int op,String owner,String method,String d,boolean itf){
       super.visitMethodInsn(op,owner,method,d,itf);
       if(op==INVOKESPECIAL&&owner.equals("java/lang/Object")&&method.equals("<init>")){
        count[0]++;super.visitVarInsn(ALOAD,1);
        super.visitMethodInsn(INVOKESTATIC,"dev/realwalkers/RestoredUndeadItems","register","(Lnet/neoforged/bus/api/IEventBus;)V",false);
       }
      }
     };
    }
   },0);
   if(count[0]!=1)throw new IllegalStateException("wrong constructor count "+count[0]);
   Files.write(Path.of(a[1],n),w.toByteArray());
  }
 }
}
