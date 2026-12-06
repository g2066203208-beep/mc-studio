// Resolve multi-cell visual anchors without altering original downloadable NBT.
// Yuushya refrigerator renders its whole model on "middle"; some saved templates
// have only bottom/top. Use the exact middle variant once at the bottom anchor.
export function visualPlan(blocks){
 const at=new Map(blocks.map(c=>[c.pos.join(','),c])),replacement=new Map(),skip=new Set(),repairs=[];
 for(const c of blocks){
  if(!/^yuushya:(?:decorated_)?refrigerator$/.test(c.id)||c.state.pos!=='bottom')continue;
  const [x,y,z]=c.pos,above=at.get([x,y+1,z].join(','));
  if(above?.id!==c.id||above.state.facing!==c.state.facing||above.state.pos!=='top')continue;
  replacement.set(c.pos.join(','),{...c,state:{...c.state,pos:'middle'},visualRepair:true});
  skip.add(above.pos.join(','));repairs.push({id:c.id,pos:c.pos,partner:above.pos,reason:'bottom/top pair without visible middle anchor'});
 }
 return {repairs,blocks:blocks.map(c=>replacement.get(c.pos.join(','))|| (skip.has(c.pos.join(','))?{...c,visualCompanion:true}:c))};
}
