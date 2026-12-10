"""Render the existing 3-D panel without placeholder text/selected note."""
import bpy,json
from pathlib import Path
from mathutils import Vector
from bpy_extras.object_utils import world_to_camera_view as proj
d=Path(__file__).resolve().parent
s=bpy.context.scene
s.camera=next(o for o in s.objects if o.name.startswith('PLAYER EYE'))
s.frame_set(1); s.render.resolution_x=1280;s.render.resolution_y=720;s.render.resolution_percentage=100
s.cycles.samples=24;s.cycles.use_denoising=False
notes={}
for o in s.objects:
 if o.name.endswith(' stamp'):
  o.hide_render=True
  q=proj(s,s.camera,o.location)
  note=o.name.removesuffix(' stamp')
  rad=.303 if '#' in note else .375
  q2=proj(s,s.camera,o.location+Vector((rad,0,0)))
  notes[note]=[q.x*1280,(1-q.y)*720,abs(q2.x-q.x)*1280]
 if o.name.startswith(('Selected C#4','Breath target aperture','Active octave marker','Saxophone title','Written tuning indication','Control line')):
  o.hide_render=True
for a,b in [('C# bevel','D# bevel'),('C# countersink','D# countersink')]:
 bpy.data.objects[a].data.materials[0]=bpy.data.objects[b].data.materials[0]
(d/'panel-projection.json').write_text(json.dumps(notes,indent=2))
s.render.filepath=str(d/'sax-panel-plate.png')
bpy.ops.render.render(write_still=True)
