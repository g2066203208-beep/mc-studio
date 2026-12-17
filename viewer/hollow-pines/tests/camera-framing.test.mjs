import assert from 'node:assert/strict';
import test from 'node:test';
import * as THREE from 'three';
import { cameraVerticalFov, localLocatorScale, localLocatorGeometry } from '../render.js';

function camera(width,height){
 const c=new THREE.PerspectiveCamera(cameraVerticalFov(width,height),width/height,.15,140);
 c.position.set(-7,13,12);c.lookAt(0,0,0);c.updateMatrixWorld();return c;
}

test('portrait keeps a readable horizontal field while desktop/landscape retain their composition',()=>{
 const tall=camera(390,844);
 const horizontal=2*Math.atan(Math.tan(THREE.MathUtils.degToRad(tall.fov)*.5)*tall.aspect)*180/Math.PI;
 assert.ok(horizontal>=27.99&&horizontal<28.01);
 assert.ok(tall.fov>55&&tall.fov<60);
 assert.equal(camera(844,390).fov,38);
 assert.equal(camera(1440,900).fov,38);
 assert.ok(camera(320,1200).fov<=70,'Very tall view must remain bounded');
});

test('real perspective projection and ground aiming round-trip after both orientations',()=>{
 const plane=new THREE.Plane(new THREE.Vector3(0,1,0),0);
 for(const [width,height] of [[390,844],[844,390],[1440,900],[320,915]]){
  const c=camera(width,height),ray=new THREE.Raycaster();
  for(const point of [new THREE.Vector3(0,0,0),new THREE.Vector3(-2,0,1),new THREE.Vector3(2,0,-1)]){
   const projected=point.clone().project(c);
   assert.ok(Math.abs(projected.x)<1&&Math.abs(projected.y)<1,'Nearby playable ground remains visible');
   ray.setFromCamera(new THREE.Vector2(projected.x,projected.y),c);
   const restored=ray.ray.intersectPlane(plane,new THREE.Vector3());
   assert.ok(restored&&restored.distanceTo(point)<1e-8,'Aiming still hits the projected ground point');
  }
 }
});

test('local occlusion locator retains readable screen size across zoom and phone orientation',()=>{
 const geometry=localLocatorGeometry(),p=geometry.attributes.position;
 assert.equal(p.count,96,'one small mesh, 32 triangles');
 assert.equal(geometry.attributes.color.count,p.count);
 const bounds=new THREE.Box3().setFromBufferAttribute(p);
 assert.ok(Math.abs(bounds.max.x-.29)<1e-6&&Math.abs(bounds.min.x+.29)<1e-6);
 for(const [width,height,pixelScale] of [[390,844,1],[844,390,1],[1440,900,2],[2560,1440,3]]){
  for(const distance of [12,18,34]){
   const c=camera(width,height);c.position.setLength(distance);c.lookAt(0,0,0);c.updateMatrixWorld();
   for(const zoom of [1,1.2]){
    c.zoom=zoom;c.updateProjectionMatrix();
    const anchor=new THREE.Vector3(.6,1.87,-.3),scale=localLocatorScale(c,anchor,height,pixelScale);
    const left=anchor.clone().add(new THREE.Vector3(-.29*scale,0,0).applyQuaternion(c.quaternion)).project(c);
    const right=anchor.clone().add(new THREE.Vector3(.29*scale,0,0).applyQuaternion(c.quaternion)).project(c);
    const css=(right.x-left.x)*width/2;
    assert.ok(Math.abs(css-Math.max(18,Math.min(26,9*pixelScale)))<1e-6,`locator width ${css} at ${width}x${height} zoom ${zoom}`);
   }
  }
 }
 geometry.dispose();
});
