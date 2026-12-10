import bpy,collections,math
from mathutils import Vector,Quaternion
def v(o,p,f,n):
 fs={a.array_index:a for a in o.animation_data.action.fcurves if a.data_path==p}
 return [fs[i].evaluate(f) for i in range(n)]
for s in bpy.data.scenes:
 keys={o['midi']:o for c in s.collection.children if c.name.startswith('02') for o in c.objects if 'midi' in o}
 n=88 if s.name.startswith('01') else 25
 assert len(keys)==n and set(keys)==set(range(21,109) if n==88 else range(60,85))
 assert sum(o['natural'] for o in keys.values())==(52 if n==88 else 15)
 fish=[o for o in s.objects if 'arrive_frame' in o]
 if n==25:
  assert s['decorative_only'] and not fish
  print(s.name,'25 keys, decorative only')
  continue
 buckets=collections.defaultdict(list)
 for o in fish:
  f=o['arrive_frame'];buckets[f].append(o);target=keys[o['midi']]
  a=v(o,'location',f,3);b=v(o,'location',f-8,3);c=v(o,'location',f-16,3)
  assert v(o,'scale',f,3)[2]>0 and v(o,'scale',f+2,3)[2]==0
  assert all(abs(a[i]-b[i])<.001 and abs(b[i]-c[i])<.001 for i in (0,1))
  assert c[2]>b[2]>a[2] and abs(a[2]-26.3)<.001
  assert (Quaternion(v(o,'rotation_quaternion',f,4))@Vector((0,0,1))).z>.999
  assert v(target,'location',f+2,3)[2]<v(target,'location',f,3)[2]
 lanes=sum(o.name.startswith('Lane ') for o in s.objects)//4
 assert lanes==88
 spans=[(o['first_pitch'],o['last_pitch']) for o in s.objects if o.get('catch_band')]
 assert len(spans)==2
 print(s.name,lanes,'straight vertical lanes;',len(fish),'impacts at net height;',sum(len(q)>1 for q in buckets.values()),'chords;',spans)
sc=next(s for s in bpy.data.scenes if s.name.startswith('01'))
assert (sc['beginner_white_keys_per_hand'],sc['normal_white_keys_per_hand'],sc['expert_white_keys_per_hand'])==(7,5,4)
left,right=sorted((o for o in sc.objects if o.get('catch_band')),key=lambda o:o.name)
assert [o['white_width'] for o in (left,right)]==[5,5]
a,b=[next(f for f in o.animation_data.action.fcurves if f.data_path=='["white_start_index"]') for o in (left,right)]
assert a.evaluate(34)==a.evaluate(63)==a.evaluate(88) and b.evaluate(34)!=b.evaluate(63)
assert b.evaluate(94)==b.evaluate(126)==b.evaluate(151) and a.evaluate(94)!=a.evaluate(126)
assert b.evaluate(126)-a.evaluate(126)==5 and a.evaluate(151)!=a.evaluate(180) and b.evaluate(151)!=b.evaluate(180)
assert all(b.evaluate(i/2)-a.evaluate(i/2)>=4.99999 for i in range(2,461))
print("5+5 normal white-key widths, independent/paired glide, no lane overlap")
