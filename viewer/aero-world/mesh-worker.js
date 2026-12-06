// Typed-buffer mesh compilation. Run in a dedicated worker; no WebGL or DOM.
// Sort by Y so one drawRange per material handles floor slicing with no rebuild.
export function compile(groups,height){
 const buckets=new Map();
 for(const g of groups){for(const p of g.parts){
  let b=buckets.get(p.material);if(!b){b={material:p.material,items:[],length:0};buckets.set(p.material,b);}
  b.items.push({p,coords:g.coords});b.length+=p.position.length*g.coords.length/3;
 }}
 const batches=[];let bytes=0;
 for(const b of buckets.values()){
  const pos=new Float32Array(b.length),norm=new Float32Array(b.length),uv=new Float32Array(b.length/3*2),ends=new Uint32Array(height);
  const owners=[];
  const layers=Array.from({length:height},()=>[]);
  for(const {p,coords} of b.items)for(let i=0;i<coords.length;i+=3)layers[coords[i+1]].push({p,x:coords[i],y:coords[i+1],z:coords[i+2]});
  let offset=0,uo=0;
  for(let y=0;y<height;y++){
   for(const {p,x,y:by,z} of layers[y]){
    for(let i=0;i<p.position.length;i+=3){pos[offset+i]=p.position[i]+x;pos[offset+i+1]=p.position[i+1]+by;pos[offset+i+2]=p.position[i+2]+z;}
    norm.set(p.normal,offset);uv.set(p.uv,uo);offset+=p.position.length;uo+=p.uv.length;owners.push(offset/3,x,by,z);
   }ends[y]=offset/3;
  }
  bytes+=pos.byteLength+norm.byteLength+uv.byteLength+ends.byteLength;
  batches.push({material:b.material,pos,norm,uv,ends,owners:Int32Array.from(owners)});
 }
 return {batches,bytes};
}
if(typeof WorkerGlobalScope!=='undefined'&&self instanceof WorkerGlobalScope){
 self.onmessage=e=>{try{const result=compile(e.data.groups,e.data.height);const transfer=result.batches.flatMap(b=>[b.pos.buffer,b.norm.buffer,b.uv.buffer,b.ends.buffer,b.owners.buffer]);self.postMessage({id:e.data.id,...result},transfer);}catch(err){self.postMessage({id:e.data.id,error:err.message});}};
}
