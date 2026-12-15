export const SCHEMA='godone.armor-assembly.v1';
export const SLOTS={
  "head.base": [
    "基础头盔",
    [
      0,
      0,
      1.51
    ]
  ],
  "torso.base": [
    "基础躯干",
    [
      0,
      0,
      1.51
    ]
  ],
  "arm.L.base": [
    "左臂",
    [
      -0.376,
      0,
      1.51
    ]
  ],
  "arm.R.base": [
    "右臂",
    [
      0.376,
      0,
      1.51
    ]
  ],
  "leg.L.base": [
    "左腿",
    [
      -0.122,
      0,
      0.76
    ]
  ],
  "leg.R.base": [
    "右腿",
    [
      0.122,
      0,
      0.76
    ]
  ],
  "boot.L.base": [
    "左靴",
    [
      -0.122,
      0,
      0
    ]
  ],
  "boot.R.base": [
    "右靴",
    [
      0.122,
      0,
      0
    ]
  ],
  "head.face": [
    "面罩",
    [
      0,
      0.252,
      1.76
    ]
  ],
  "head.top": [
    "头顶",
    [
      0,
      0,
      2.04
    ]
  ],
  "head.L.side": [
    "左头饰",
    [
      -0.275,
      0,
      1.76
    ]
  ],
  "head.R.side": [
    "右头饰",
    [
      0.275,
      0,
      1.76
    ]
  ],
  "head.hair": [
    "后发",
    [
      0,
      -0.25,
      1.79
    ]
  ],
  "torso.chest": [
    "胸外甲",
    [
      0,
      0.165,
      1.24
    ]
  ],
  "shoulder.L": [
    "左肩",
    [
      -0.376,
      0,
      1.51
    ]
  ],
  "shoulder.R": [
    "右肩",
    [
      0.376,
      0,
      1.51
    ]
  ],
  "forearm.L": [
    "左护腕",
    [
      -0.376,
      0.0,
      0.96
    ]
  ],
  "forearm.R": [
    "右护腕",
    [
      0.376,
      0.0,
      0.96
    ]
  ],
  "leg.L.compound": [
    "左复合腿甲",
    [
      -0.122,
      0,
      0.76
    ]
  ],
  "leg.R.compound": [
    "右复合腿甲",
    [
      0.122,
      0,
      0.76
    ]
  ],
  "boot.L.overlay": [
    "左靴外甲",
    [
      -0.122,
      0.12,
      0.13
    ]
  ],
  "boot.R.overlay": [
    "右靴外甲",
    [
      0.122,
      0.12,
      0.13
    ]
  ],
  "drape.front": [
    "前裙片",
    [
      0,
      0.17,
      0.76
    ]
  ],
  "cape.back": [
    "后披风",
    [
      0,
      -0.17,
      1.51
    ]
  ],
  "torso.belt": [
    "腰带",
    [
      0,
      0,
      0.8
    ]
  ],
  "back.sword-ornament": [
    "背部饰剑",
    [
      0,
      -0.3,
      1.37
    ]
  ],
  "knee.L": [
    "左护膝",
    [
      -0.122,
      0.15,
      0.4
    ]
  ],
  "knee.R": [
    "右护膝",
    [
      0.122,
      0.15,
      0.4
    ]
  ],
  "drape.L.side": [
    "左侧垂片",
    [
      -0.22,
      0.0,
      0.75
    ]
  ],
  "drape.R.side": [
    "右侧垂片",
    [
      0.22,
      0.0,
      0.75
    ]
  ],
  "waist.sheath": [
    "腰挂剑鞘",
    [
      0,
      0.0,
      0.78
    ]
  ],
  "leg.L.cloth": [
    "左腿布",
    [
      -0.122,
      0.0,
      0.66
    ]
  ],
  "leg.R.cloth": [
    "右腿布",
    [
      0.122,
      0.0,
      0.66
    ]
  ],
  "head.horns": [
    "角饰",
    [
      0.0,
      0.0,
      1.95
    ]
  ],
  "head.hat": [
    "帽子",
    [
      0.0,
      0.0,
      1.95
    ]
  ]
};
export function canonical(s){if(typeof s!=="string"||!Object.hasOwn(SLOTS,s))throw Error("未知的挂点槽位："+s);return s;}
export function vec(v,m=2048){return Array.isArray(v)&&v.length===3&&v.every(x=>Number.isFinite(x)&&Math.abs(x)<=m)}
export function parseLibrary(o){
 if(!o||o.schema!==SCHEMA||!Array.isArray(o.parts)||!o.parts.length||o.parts.length>12000)throw Error('这不是有效的 Godone Blender 部件库');
 const validTexture=x=>typeof x==='string' && x.length<=12_000_000&&/^data:image\/(?:png|jpeg|webp);base64,[a-zA-Z0-9+/=]+$/.test(x);
 const textures=new Map();
 for(const [k,t] of Object.entries(o.textures||{})){if(!validTexture(t))throw Error('只接受嵌入式本机图片');textures.set(k,t);}
 const seen=new Set();let total=0;
 return o.parts.map(p=>{
  if(!p||typeof p.id!=='string'||!p.id.trim()||p.id.length>230||seen.has(p.id)||!vec(p.anchor))throw Error('部件编号重复或缺少有效挂点');
  seen.add(p.id);
  const prepare=m=>{
   if(!Array.isArray(m.vertices)||!m.vertices.length||!m.vertices.every(v=>vec(v))||!Array.isArray(m.faces)||!m.faces.length)throw Error('部件网格无效：'+p.id);
   for(const f of m.faces)if(!Array.isArray(f)||f.length<3||f.length>100||f.some(i=>!Number.isInteger(i)||i<0||i>=m.vertices.length))throw Error('面索引无效：'+p.id);
   total+=m.vertices.length;if(total>1_000_000)throw Error('模型点数过多');
   if(m.uv!=null&&(!Array.isArray(m.uv)||m.uv.length!==m.faces.length||m.uv.some((face,i)=>!Array.isArray(face)||face.length!==m.faces[i].length||face.some(v=>!Array.isArray(v)||v.length!==2||v.some(a=>!Number.isFinite(a))))))throw Error('贴图坐标无效：'+p.id);
   const texture=m.texture ? (textures.get(m.texture)||m.texture):null;
   if(texture&&!validTexture(texture))throw Error('禁止载入外部贴图网址');
   let texturesByFace=m.texturesByFace;
   if(texturesByFace!=null){if(!Array.isArray(texturesByFace)||texturesByFace.length!==m.faces.length)throw Error('逐面贴图表无效');texturesByFace=texturesByFace.map(key=>{if(!key)return null;const value=textures.get(key);if(!value)throw Error('未找到逐面贴图');return value});}
   return {...m,texture,texturesByFace};
  };
  const meshes=Array.isArray(p.pieces)?p.pieces.map(prepare):[prepare(p)];
  if(!meshes.length)throw Error('零件组没有网格：'+p.id);
  return {...p,slot:canonical(p.slot),suit:String(p.suit||'本地部件').slice(0,100),name:String(p.name||p.id).slice(0,120),anchor:p.anchor,exclusive:Array.isArray(p.exclusive)?p.exclusive.filter(k=>Object.hasOwn(SLOTS,k)):[],meshes};
 });
}
export function snapDelta(target,anchor){if(!vec(target)||!vec(anchor))throw Error('无效挂点');return target.map((v,i)=>v-anchor[i])}
const HEAD_COVERS=new Set(['head.base','head.hat']);
function slotConflict(a,b){
 if(a.slot===b.slot)return false;
 if(HEAD_COVERS.has(a.slot)&&HEAD_COVERS.has(b.slot))return a.suit!==b.suit;
 return a.exclusive?.includes(b.slot)||b.exclusive?.includes(a.slot)||false;
}
export function withPart(previous,slot,next,parts){
 const result={...previous};if(!next){delete result[slot];return result;}
 if(next.slot!==slot)throw Error('零件不能挂在这个槽位');
 for(const [k,id] of Object.entries(result)){
  const old=parts.find(p=>p.id===id);if(!old||!slotConflict(next,old))continue;
  throw Error('「'+next.name+'」与「'+old.name+'」不兼容；原件已保留。要换，请先卸下「'+SLOTS[k][0]+'」。');
 }
 result[slot]=next.id;return result;
}
export function presetFor(choices){return {schema:'godone.armor-preset.v1',slots:Object.fromEntries(Object.entries(choices).filter(([,id])=>typeof id==='string'&&id))}}
export function readPreset(o,library){
 if(o?.schema!=='godone.armor-preset.v1'||!o.slots||typeof o.slots!=='object'||Array.isArray(o.slots))throw Error('无效的搭配文件');
 const slots={},used=[];
 for(const [s,id] of Object.entries(o.slots)){
  const part=library.find(p=>p.id===id); if(!Object.hasOwn(SLOTS,s)||!part||part.slot!==s) throw Error('缺少对应部件库或槽位不符：'+s);
  const other=used.find(p=>slotConflict(part,p)); if(other)throw Error('搭配里有互斥零件：「'+other.name+'」与「'+part.name+'」');
  slots[s]=id;used.push(part);
 }
 return slots;
}
