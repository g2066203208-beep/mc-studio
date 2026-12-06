import * as THREE from 'three';
import {specialShape} from './special-blocks.js';

/**
 * Read user-owned Minecraft/Create/Simulated JARs IN MEMORY, not as executable code.
 * Importing a Mod JAR cannot execute a JVM Mod or BlockEntity mechanics in WebGL.
 * Support: common vanilla JSON parent models, variants, basic multipart, element rotations,
 * element texture UVs. Dynamic BER/animated block entities are NOT supported.
 */
const SIDES=['north','south','east','west','up','down'];
const FACE={north:[[1,0,0],[0,0,0],[1,1,0],[0,1,0]],south:[[0,0,1],[1,0,1],[0,1,1],[1,1,1]],
  east:[[1,0,1],[1,0,0],[1,1,1],[1,1,0]],west:[[0,0,0],[0,0,1],[0,1,0],[0,1,1]],
  up:[[0,1,1],[1,1,1],[0,1,0],[1,1,0]],down:[[0,0,0],[1,0,0],[0,0,1],[1,0,1]]};
const BASE_CUBE={from:[0,0,0],to:[16,16,16],faces:Object.fromEntries(SIDES.map(side=>[side,{texture:'#all'}]))};
const MAX_FILE_SIZE=180*1024*1024;

function refPath(name,folder,defaultNamespace='minecraft'){
  const pos=name.indexOf(':');
  const ns=pos<0?defaultNamespace:name.slice(0,pos);
  const target=pos<0?name:name.slice(pos+1);
  if(!/^[a-z0-9_.-]+$/.test(ns)||!target||target.includes('..')||! /^[a-z0-9_./-]+$/.test(target))return null;
  return 'assets/'+ns+'/'+folder+'/'+target+(folder==='textures'?'.png':'.json');
}
function isWhenMatch(when,state){
  if(!when)return true;
  if(Array.isArray(when.OR))return when.OR.some(x=>isWhenMatch(x,state));
  if(Array.isArray(when.AND))return when.AND.every(x=>isWhenMatch(x,state));
  return Object.entries(when).every(([key,value])=>String(value).split('|').includes(String(state[key]??'')));
}
export class ModResourceLoader{
  constructor(){
    this.archives=[];this.fileIndex=new Map();this.catalog=new Set();this.jsonCache=new Map();this.textureCache=new Map();
    this.modelCache=new Map();this.shapeCache=new Map();this.urls=[];this.generation=0;
  }
  async addFiles(files){
    if(typeof JSZip==='undefined')throw new Error('JSZip not loaded. Check CDN connection.');
    let found=0;
    const visit=async(name,zip,size,depth)=>{
      let n=0;
      for(const p of Object.keys(zip.files)){
        const m=p.match(/^assets\/([a-z0-9_.-]+)\/blockstates\/([a-z0-9_./-]+)\.json$/);
        if(m){this.catalog.add(m[1]+':'+m[2]);n++;}
      }
      found+=n;
      this.archives.push({name,zip,blocks:n,size});for(const [path,entry] of Object.entries(zip.files)){if(!entry.dir&&path.startsWith('assets/'))this.fileIndex.set(path,entry);}
      if(depth>=2)return;
      // Bundled Aeronautics may nest Simulated and Offroad in NeoForge JarJar.
      // These are data archives only. Never execute any uploaded Java class.
      const nested=Object.keys(zip.files).filter(p=>
        /(?:^|\/)(?:jarjar|jars)\/[^/]+\.jar$/i.test(p)).slice(0,20);
      for(const p of nested){
        const f=zip.file(p);
        if(!f||f._data?.uncompressedSize>MAX_FILE_SIZE)continue;
        try{
          const bytes=await f.async('uint8array');
          const embedded=await JSZip.loadAsync(bytes);
          await visit(name+'!/'+p,embedded,bytes.byteLength,depth+1);
        }catch(e){console.warn('Nested original mod JAR unreadable',p,e);}
      }
    };
    for(const file of files){
      if(!/\.(jar|zip)$/i.test(file.name)||file.size>MAX_FILE_SIZE)
        throw new Error('Only .jar/.zip under 180 MB: '+file.name);
      await visit(file.name,await JSZip.loadAsync(file),file.size,0);
    }
    this.generation++;
    this.jsonCache.clear();this.modelCache.clear();this.shapeCache.clear();this.textureCache.clear();
    return {newBlockstates:found,total:this.catalog.size,archives:this.archives.length};
  }
  rebuildIndex(){this.fileIndex.clear();for(const a of this.archives)for(const [path,entry] of Object.entries(a.zip.files)){if(!entry.dir&&path.startsWith('assets/'))this.fileIndex.set(path,entry);}}
  async file(relativePath){return this.fileIndex.get(relativePath)||null;}
  async json(name,folder,namespace='minecraft'){
    const key=refPath(name,folder,namespace);
    if(!key)return null;
    if(this.jsonCache.has(key))return this.jsonCache.get(key);
    const file=await this.file(key);
    let result=null;
    if(file)try{result=JSON.parse(await file.async('text'));}catch(e){console.warn('Bad JSON resource',key,e);}
    this.jsonCache.set(key,result);
    return result;
  }
  async texture(path,ns){
    const filePath=refPath(path,'textures',ns);
    if(!filePath)return null;
    if(this.textureCache.has(filePath))return this.textureCache.get(filePath);
    const f=await this.file(filePath);
    if(!f){this.textureCache.set(filePath,null);return null;}
    const bytes=await f.async('uint8array');
    const blob=new Blob([bytes],{type:'image/png'}), url=URL.createObjectURL(blob);
    
    try{
      const tex=await new THREE.TextureLoader().loadAsync(url);
      tex.magFilter=THREE.NearestFilter;tex.minFilter=THREE.NearestFilter;
      tex.generateMipmaps=false;tex.colorSpace=THREE.SRGBColorSpace;
      this.textureCache.set(filePath,tex);return tex;
    }catch(e){this.textureCache.set(filePath,null);return null;}finally{URL.revokeObjectURL(url);}
  }
  async model(name,seen=new Set(),namespace='minecraft'){
    const n=name.includes(':')?name:namespace+':'+name;
    if(seen.has(n))return null;seen.add(n);
    if(this.modelCache.has(n))return this.modelCache.get(n);
    const own=await this.json(n,'models');
    if(!own)return null;
    let parent=null;
    if(own.parent && !own.parent.startsWith('builtin/')){
      // Minecraft unqualified model references are minecraft namespaced.
      parent=await this.model(own.parent,seen,'minecraft');
    }
    const out={...parent,...own,textures:{...(parent?.textures||{}),...(own.textures||{})},
      elements:own.elements||parent?.elements||[]};
    if(!out.elements.length && /(?:^|:)block\/(?:cube_all|cube|cube_mirrored|cube_bottom_top|column)$/.test(own.parent||'')){
      out.elements=[BASE_CUBE];
    }
    this.modelCache.set(n,out);return out;
  }
  async variants(id,state){
    const data=await this.json(id,'blockstates');
    if(!data)return [];
    if(data.variants){
      let best=null,score=-1;
      for(const [key,value] of Object.entries(data.variants)){
        const args=key?key.split(',').map(p=>p.split('=')):[];
        if(args.every(([prop,val])=>String(state[prop]??'')===val)&&args.length>score){
          best=value;score=args.length;
        }
      }
      if(best===null)best=data.variants[''];
      return best?[Array.isArray(best)?best[0]:best]:[];
    }
    const result=[];
    for(const part of data.multipart||[]){
      if(!isWhenMatch(part.when,state))continue;
      const apply=part.apply;result.push(Array.isArray(apply)?apply[0]:apply);
    }
    return result;
  }
  async buildShape(id,state={}){
    const key=id+'|'+JSON.stringify(Object.entries(state).sort(([a],[b])=>a.localeCompare(b)));
    if(this.shapeCache.has(key))return this.shapeCache.get(key).clone(true);
    const special=await specialShape(this,id,state);if(special){this.shapeCache.set(key,special);return special.clone(true);}
    // Some native block entity renderers ship an empty block JSON but provide
    // an authored 3D inventory model in the same official resource archive.
    const barrel=id==='kaleidoscope_tavern:barrel',shaker=id==='kaleidoscope_tavern:shaker';
    let variants;
    if(barrel||shaker){
      const nativeModel=barrel?'kaleidoscope_tavern:item/barrel':'kaleidoscope_tavern:item/shaker_3d';
      if(!(await this.model(nativeModel))?.elements?.length)return null;
      if(barrel){
        if(!/^[0-8]$/.test(state.index??'')||!['floor','wall','ceiling'].includes(state.layer))return null;
        if(state.index!=='4'||state.layer!=='floor'){
          const companion=new THREE.Group();companion.userData.intentionalBlank=true;this.shapeCache.set(key,companion);return companion.clone(true);
        }
      }
      variants=[{model:nativeModel,y:barrel?({north:180,east:270,south:0,west:90}[state.facing]??180):0}];
    }else variants=await this.variants(id,state);
    if(!variants.length)return null;
    const complete=new THREE.Group(),ns=id.split(':')[0];
    for(const v of variants){
      if(!v?.model)continue;
      const model=await this.model(v.model,new Set(),ns);
      if(!model)continue;
      const parts=model.loader==='neoforge:composite'&&model.children?Object.values(model.children).map(child=>({...model,...child,textures:{...model.textures,...child.textures},elements:child.elements||[]})):[model];
      const assembled=new THREE.Group();
      for(const part of parts)for(const el of part.elements||[]){
        if(!el.from||!el.to)continue;
        const elGroup=new THREE.Group();
        const center=new THREE.Vector3(...(el.rotation?.origin||[8,8,8])).divideScalar(16).addScalar(-.5);
        const from=el.from.map(n=>n/16-.5),to=el.to.map(n=>n/16-.5);
        for(const [side,face] of Object.entries(el.faces||{})){
          if(!FACE[side])continue;
          let texId=face.texture;
          for(let i=0;i<9&&texId?.startsWith('#');i++)texId=part.textures?.[texId.slice(1)];
          if(!texId)continue;
          // Townscape's connected glass stores tinted pane alpha in its PNG,
          // not in the inherited model JSON. Render each zero-thickness pane once.
          const townGlass=/^yuushya:(?:gray|white|black|cyan|red|oak)_windows_[012]$/.test(id)&&texId.includes('/frame_nctm/');
          if(townGlass&&from[2]===to[2]&&side==='south'&&el.faces.north)continue;
          const tex=await this.texture(texId,ns);
          if(!tex)continue;
          const vert=FACE[side].map(p=>[p[0]?to[0]:from[0],p[1]?to[1]:from[1],p[2]?to[2]:from[2]]);
          const arr=[...vert[0],...vert[1],...vert[2],...vert[1],...vert[3],...vert[2]];
          const uv=face.uv||({down:[el.from[0],16-el.to[2],el.to[0],16-el.from[2]],up:[el.from[0],el.from[2],el.to[0],el.to[2]],north:[16-el.to[0],16-el.to[1],16-el.from[0],16-el.from[1]],south:[el.from[0],16-el.to[1],el.to[0],16-el.from[1]],west:[el.from[2],16-el.to[1],el.to[2],16-el.from[1]],east:[16-el.to[2],16-el.to[1],16-el.from[2],16-el.from[1]]})[side];
          const u0=uv[0]/16,u1=uv[2]/16,v0=1-uv[1]/16,v1=1-uv[3]/16;
          // JSON face rotation permutes the corners of this atlas sub-rectangle.
          // Rotating atlas-space UVs would read a completely different texture region.
          const pts=[[0,0],[1,0],[0,1],[1,0],[1,1],[0,1]];
          const rotate=((face.rotation||0)/90)%4;
          const uvs=pts.flatMap(([u,v])=>{
             if(rotate===1)[u,v]=[v,1-u];
             else if(rotate===2)[u,v]=[1-u,1-v];
             else if(rotate===3)[u,v]=[1-v,u];
             return [u0+(u1-u0)*u,v1+(v0-v1)*v];
          });
          const geo=new THREE.BufferGeometry();
          geo.setAttribute('position',new THREE.Float32BufferAttribute(arr,3));
          geo.setAttribute('uv',new THREE.Float32BufferAttribute(uvs,2));
          geo.computeVertexNormals();
          const mesh=new THREE.Mesh(geo,new THREE.MeshStandardMaterial({
            map:tex,color:face.tintindex!==undefined&&id.includes('leaves')?0x72a44c:0xffffff,roughness:.94,metalness:0,alphaTest:.15,transparent:townGlass||id==='minecraft:glass'||part.render_type==='minecraft:translucent',depthWrite:!townGlass,forceSinglePass:townGlass,side:THREE.DoubleSide}));
          mesh.castShadow=true;mesh.receiveShadow=true;
          if(el.rotation?.angle){
            mesh.position.sub(center);
            elGroup.position.copy(center);
          }
          elGroup.add(mesh);
        }
        if(el.rotation?.angle){
          elGroup.rotation[el.rotation.axis]=THREE.MathUtils.degToRad(el.rotation.angle);
        }
        assembled.add(elGroup);
      }
      assembled.rotation.order='YXZ';
      assembled.rotation.set(-THREE.MathUtils.degToRad(v.x||0),-THREE.MathUtils.degToRad(v.y||0),0);
      if(barrel||shaker){
        const box=new THREE.Box3().setFromObject(assembled);
        if(box.isEmpty())continue;
        const size=box.getSize(new THREE.Vector3()),center=box.getCenter(new THREE.Vector3());
        const factor=barrel?Math.min(2.92/size.x,2.92/size.y,2.92/size.z):Math.min(1,.48/Math.max(size.x,size.z),.72/size.y);
        assembled.scale.setScalar(factor);
        assembled.position.set(-center.x*factor,-.5-box.min.y*factor,-center.z*factor);
      }
      complete.add(assembled);
    }
    let meshCount=0;complete.traverse(o=>{if(o.isMesh)meshCount++;});if(!meshCount){if(variants.every(v=>v?.model==='yuushya:extra_building_material/blank')){complete.userData.intentionalBlank=true;this.shapeCache.set(key,complete);return complete.clone(true);}return null;}
    this.shapeCache.set(key,complete);
    return complete.clone(true);
  }
}
