import java.nio.file.*;import java.util.zip.*;import org.objectweb.asm.*;
class RandomWoundHook {
 public static void main(String[] a)throws Exception{
  String path="dev/realwalkers/WalkerPlayerView.class";
  try(var jar=new ZipFile(a[0])){
   var r=new ClassReader(jar.getInputStream(jar.getEntry(path)));var w=new ClassWriter(r,0);int[] n={0};
   r.accept(new ClassVisitor(Opcodes.ASM9,w){
    public MethodVisitor visitMethod(int aa,String name,String d,String s,String[] ex){
     return new MethodVisitor(Opcodes.ASM9,super.visitMethod(aa,name,d,s,ex)){
      public void visitMethodInsn(int op,String owner,String fn,String desc,boolean itf){
       if(op==Opcodes.INVOKESTATIC && owner.equals("dev/realwalkers/UndeadLook") && fn.equals("skin") && desc.startsWith("(Ljava/util/UUID;I)")){owner="dev/realwalkers/ProceduralWounds";n[0]++;}
       super.visitMethodInsn(op,owner,fn,desc,itf);
      }
     };
    }},0);
    if(n[0]!=1)throw new IllegalStateException("expected one hook, got "+n[0]);Files.write(Path.of(a[1],path),w.toByteArray());
  }
 }
}
