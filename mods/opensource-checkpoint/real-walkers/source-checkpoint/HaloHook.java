import java.nio.file.*;
import java.util.zip.*;
import org.objectweb.asm.*;
class HaloHook {
public static void main(String[] args) throws Exception {
 var name="dev/realwalkers/AngelWingsLayer.class";
 try(var zip=new ZipFile(args[0])) {
 var r=new ClassReader(zip.getInputStream(zip.getEntry(name)));
 var w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);
 int[] count={0,0,0};
 r.accept(new ClassVisitor(Opcodes.ASM9,w) {
 public MethodVisitor visitMethod(int a,String n,String d,String s,String[] e) {
 var m=super.visitMethod(a,n,d,s,e);
 if(!n.equals("render")||!d.contains("LivingEntity;"))return m;
 return new MethodVisitor(Opcodes.ASM9,m){
 public void visitFieldInsn(int op,String owner,String n,String d) {
 if(op==Opcodes.GETSTATIC&&n.equals("BONES")&&count[0]++==0){
 super.visitVarInsn(Opcodes.ILOAD,11); super.visitVarInsn(Opcodes.FLOAD,8);super.visitVarInsn(Opcodes.ALOAD,1);super.visitVarInsn(Opcodes.ALOAD,2);
 super.visitMethodInsn(Opcodes.INVOKESTATIC,"dev/realwalkers/IsolatedHaloAnchor","draw","(IFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",false);
 }
 super.visitFieldInsn(op,owner,n,d);
 }
 public void visitMethodInsn(int op,String owner,String n,String d,boolean iface) {
 if(n.equals("draw")&&owner.equals("dev/realwalkers/AngelWingsLayer")&&++count[1]==2){
  // Discard the old head-only mesh call, leaving the wing mesh path intact.
  for(int i=0;i<8;i++)super.visitInsn(Opcodes.POP);
  return;
 }
 super.visitMethodInsn(op,owner,n,d,iface);
 if(n.equals("translateAndRotate")&&owner.endsWith("/ModelPart")&&++count[2]==1){
  super.visitVarInsn(Opcodes.ALOAD,1);super.visitVarInsn(Opcodes.ALOAD,4);
  super.visitVarInsn(Opcodes.FLOAD,5);super.visitVarInsn(Opcodes.FLOAD,6);super.visitVarInsn(Opcodes.FLOAD,14);
  super.visitMethodInsn(Opcodes.INVOKESTATIC,"dev/realwalkers/IsolatedHaloAnchor","wingPose",
   "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/LivingEntity;FFF)V",false);
 }
 }};
 }},0);
 if(count[0]!=1||count[1]!=2||count[2]!=2)throw new IllegalStateException("Wrong test base: "+count[0]);
 Files.write(Path.of(args[1],name),w.toByteArray());
 }}}
