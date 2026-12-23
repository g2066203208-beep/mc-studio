import bpy
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene
print('SHADOW',[(p.identifier,getattr(s.eevee,p.identifier,None)) for p in s.eevee.bl_rna.properties if 'shadow' in p.identifier or 'ray' in p.identifier],flush=True)
for light in bpy.data.lights:
 print('LIGHT',light.name,[(p.identifier,getattr(light,p.identifier,None)) for p in light.bl_rna.properties if 'shadow' in p.identifier],flush=True)
 if hasattr(light,'use_shadow'): light.use_shadow=False
if hasattr(s.eevee,'use_shadows'):s.eevee.use_shadows=False
s.render.filepath=R+'/localref/Feather_Fur_Lesson_08_NoSelfShadow.png'
bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_08_NoSelfShadow.blend',compress=True)
bpy.ops.render.render(write_still=True)
