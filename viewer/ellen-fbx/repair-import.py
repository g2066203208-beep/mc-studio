from pathlib import Path
import sys
p=Path(sys.argv[1] if len(sys.argv)>1 else 'viewer/ellen-fbx/index.html')
s=p.read_text()
assert 'const box=new THREE.Box3().setFromObject(obj),size=' in s
s=s.replace('</style>', '''
aside,.stage,.hud,.panel{min-width:0}.stage{overflow:hidden}.drop{overflow-wrap:anywhere}#modelName{max-width:430px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.hud>.panel{max-width:55%}.shell{min-width:0}.bottom .panel{min-width:0}button:focus-visible{outline:2px solid #7de0ff}
@media(max-width:760px){.hud{flex-direction:column;gap:6px}.hud>.panel{max-width:100%;width:100%}#modelName{max-width:100%}.toolbar{max-width:100%;justify-content:flex-start}.bottom .panel{max-width:58%}.shell{min-width:0}aside{overflow:hidden}.drop{word-break:break-all}}
</style>''',1)
s=s.replace('<label class="check"><input id="wire"', '<label class="check"><input id="focus" type="checkbox" checked>跟随人物（取消显示全场景）</label><label class="check"><input id="texturePreview" type="checkbox" checked>贴图预览（关闭游戏顶点遮罩）</label><label class="check"><input id="wire"',1)
s=s.replace('let root=null,mixer=null,actions=[],active=null,skeletonHelper=null,playing=true,materials=[];', 'let root=null,mixer=null,actions=[],active=null,skeletonHelper=null,playing=true,materials=[];let followBone=null,followReady=false;const followLast=new THREE.Vector3(),followNow=new THREE.Vector3(),followDelta=new THREE.Vector3();')
helpers='''
function assetBounds(obj){const box=new THREE.Box3();obj.updateMatrixWorld(true);obj.traverse(o=>{if(o.isMesh&&(!$('focus').checked||!/weapon/i.test(o.name)))box.union(new THREE.Box3().setFromObject(o,true))});return box.isEmpty()?new THREE.Box3().setFromObject(obj,true):box}
function followActor(){if(!followBone||!followReady||!$('focus').checked)return;root.updateMatrixWorld(true);followBone.getWorldPosition(followNow);followDelta.subVectors(followNow,followLast);camera.position.add(followDelta);controls.target.add(followDelta);grid.position.x+=followDelta.x;grid.position.z+=followDelta.z;followLast.copy(followNow)}
function prepareDisplayMaterial(m){if(!m.userData.originalPreview){m.userData.originalPreview={color:m.color?.clone(),vertexColors:m.vertexColors}}const orig=m.userData.originalPreview;if(m.map&&$('texturePreview').checked){m.vertexColors=false;if(m.color)m.color.set(0xffffff)}else{m.vertexColors=orig.vertexColors;if(m.color&&orig.color)m.color.copy(orig.color)}m.needsUpdate=true}
'''
s=s.replace('function frameObject(obj){',helpers+'function frameObject(obj){',1)
s=s.replace('const box=new THREE.Box3().setFromObject(obj),size=', 'const box=assetBounds(obj),size=',1)
s=s.replace('function disposeOld(){','function disposeOld(){followBone=null;followReady=false;',1)
s=s.replace("m.side=THREE.DoubleSide;m.wireframe=$('wire').checked", "m.side=THREE.DoubleSide;m.wireframe=$('wire').checked;prepareDisplayMaterial(m)")
s=s.replace('grid.position.y=new THREE.Box3().setFromObject(root).min.y;', 'grid.position.copy(box.center);grid.position.y=assetBounds(root).min.y;')
s=s.replace('buildTree(root);', "root.updateMatrixWorld(true);followBone=root.getObjectByName('Bip001_Pelvis')||root.getObjectByName('Bip002_Pelvis');if(followBone){followBone.getWorldPosition(followLast);followReady=true}buildTree(root);",1)
s=s.replace('const b=new THREE.Box3().setFromObject(root),s=b.getSize', 'const b=assetBounds(root),s=b.getSize',1)
s=s.replace("$('grid').onchange=", "$('focus').onchange=()=>{if(root){frameObject(root);if(followBone)followBone.getWorldPosition(followLast)}};$('texturePreview').onchange=()=>materials.forEach(prepareDisplayMaterial);$('grid').onchange=",1)
s=s.replace('if(mixer&&playing)mixer.update(dt);controls.update();', 'if(mixer&&playing)mixer.update(dt);followActor();controls.update();',1)
s=s.replace('root.updateMatrixWorld(true)}},view}', 'root.updateMatrixWorld(true);followActor()}},view}',1)
s=s.replace('aside,.stage,.hud,.panel{min-width:0}', 'aside,.stage,.hud,.panel{min-width:0}aside{overflow-x:hidden}select{min-width:0;max-width:100%}')
s=s.replace('<label class="check"><input id="wire"', '<label class="check"><input id="aux" type="checkbox">显示原文件辅助网格</label><label class="check"><input id="wire"',1)
s=s.replace('meshes++;verts+=', "o.userData.auxiliary=/HairShadow|0004_Ellen_Face|0006_Ellen_Weapon_1/.test(o.name);if(o.userData.auxiliary)o.visible=$('aux').checked;meshes++;verts+=",1)
s=s.replace("$('focus').onchange=", "$('aux').onchange=()=>root?.traverse(o=>{if(o.userData.auxiliary)o.visible=$('aux').checked});$('focus').onchange=",1)
s=s.replace('if(o.isMesh&&(', 'if(o.isMesh&&o.visible&&(',1)
s=s.replace('new THREE.Vector3(max*1.35,max*.82,max*1.7)', 'new THREE.Vector3(max*1.35,max*.82,max*1.7).multiplyScalar(Math.max(1,1/camera.aspect))',1)
s=s.replace('m=Math.max(s.x,s.y,s.z)||2;', 'm=(Math.max(s.x,s.y,s.z)||2)*Math.max(1,1/camera.aspect);',1)
s=s.replace('renderer.setSize(w,h,false)};', 'renderer.setSize(w,h,false);if(root)frameObject(root)};',1)
p.write_text(s)
print('PATCHED actual model framing, root-motion tracking, source-texture preview, mobile overflow')
