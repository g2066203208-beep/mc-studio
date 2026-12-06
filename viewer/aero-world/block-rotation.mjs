const ring=['north','east','south','west'];
export function rotateState(state={},turn=1){
 const next={...state},n=((turn%4)+4)%4;
 for(const k of ['facing','horizontal_facing','horizontal_direction','direction']){
  const i=ring.indexOf(next[k]);if(i!==-1)next[k]=ring[(i+n)%4];
 }
 for(const k of ['axis','horizontal_axis'])if(n%2&&['x','z'].includes(next[k]))next[k]=next[k]==='x'?'z':'x';
 if(typeof next.rotation==='string'&&/^(?:[0-9]|1[0-5])$/.test(next.rotation))next.rotation=String((Number(next.rotation)+4*n)%16);
 return Object.keys(next).some(k=>next[k]!==state[k])?next:null;
}
export function rotationGroup(block,blocks){
 if(/(?:_bed|double_chest)$/.test(block.id)||(/:.*chest$/.test(block.id)&&['left','right'].includes(block.state.type)))return null;
 let labels=[],prop,at;
 if(/_door$/.test(block.id)){labels=['lower','upper'];prop='half';}
 if(/:refrigerator$/.test(block.id)&&['bottom','middle','top'].includes(block.state.pos)){labels=['bottom','middle','top'];prop='pos';}
 if(!prop)return [block];
 at=labels.indexOf(block.state[prop]);if(at<0)return null;
 const [x,y,z]=block.pos, same=blocks.filter(b=>b.id===block.id&&b.pos[0]===x&&b.pos[2]===z&&b.state.facing===block.state.facing);
 const result=labels.map((label,j)=>same.find(b=>b.pos[1]===y-at+j&&b.state[prop]===label));
 return result.every(Boolean)?result:null;
}
