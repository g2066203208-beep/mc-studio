import * as THREE from 'three';
export const modelKey=c=>c.id+'|'+JSON.stringify(Object.entries(c.state||{}).sort(([a],[b])=>a.localeCompare(b)));
export class PreparedModels{
 constructor(){this.payload=null;this.pending=null;this.textureCache=new Map();this.materialCache=new Map();}
 reset(){this.payload=null;this.pending=null;}
 async load(){if(this.payload)return this.payload;if(!this.pending)this.pending=fetch('./prepared/models.json').then(r=>{if(!r.ok)throw Error('模型资源 '+r.status);return r.json()}).then(p=>{if(p.schema!==1)throw Error('模型资源版本错误');this.payload=p;return p;}).catch(e=>{this.pending=null;throw e;});return this.pending;}
 async texture(id){if(!this.textureCache.has(id)){this.textureCache.set(id,new THREE.TextureLoader().loadAsync(this.payload.textures[id]).then(t=>{t.magFilter=THREE.NearestFilter;t.minFilter=THREE.NearestMipmapLinearFilter;t.generateMipmaps=true;t.colorSpace=THREE.SRGBColorSpace;t.anisotropy=4;return t;}));}return this.textureCache.get(id);}
 async material(m){const k=JSON.stringify(m);if(!this.materialCache.has(k))this.materialCache.set(k,this.texture(m.texture).then(map=>new THREE.MeshStandardMaterial({map,color:m.color,transparent:m.transparent,alphaTest:m.alphaTest,side:m.side,roughness:.94,metalness:0})));return this.materialCache.get(k);}
 async shape(key){await this.load();const parts=this.payload.models[key];if(!parts)return null;const group=new THREE.Group();for(const p of parts){const g=new THREE.BufferGeometry();g.setAttribute('position',new THREE.Float32BufferAttribute(p.p,3));g.setAttribute('normal',new THREE.Float32BufferAttribute(p.n,3));g.setAttribute('uv',new THREE.Float32BufferAttribute(p.uv,2));group.add(new THREE.Mesh(g,await this.material(p.material)));}return group;}
}
