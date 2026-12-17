import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {createHash} from 'node:crypto';

const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const third=path.join(root,'node_modules/three');
function copy(src,dst){fs.mkdirSync(path.dirname(dst),{recursive:true});fs.copyFileSync(src,dst);}
for(const file of ['three.module.min.js','three.core.min.js'])copy(path.join(third,'build',file),path.join(root,'vendor/three',file));
copy(path.join(third,'LICENSE'),path.join(root,'vendor/three/LICENSE'));
copy(path.join(root,'node_modules/peerjs/dist/peerjs.min.js'),path.join(root,'vendor/peerjs.min.js'));
copy(path.join(root,'node_modules/peerjs/LICENSE'),path.join(root,'vendor/peerjs-LICENSE'));
const map=path.join(root,'node_modules/peerjs/dist/peerjs.min.js.map');if(fs.existsSync(map))copy(map,path.join(root,'vendor/peerjs.min.js.map'));
const copied=new Set();
function addon(relative){
 if(copied.has(relative))return;
 if(relative.startsWith('..')||path.isAbsolute(relative))throw new Error('Unsafe addon path');
 const source=path.join(third,'examples/jsm',relative);const text=fs.readFileSync(source,'utf8');
 copied.add(relative);copy(source,path.join(root,'vendor/three/addons',relative));
 for(const match of text.matchAll(/(?:from\s*|import\s*)['"]([^'"]+)['"]/g)){
  const spec=match[1];if(spec.startsWith('.'))addon(path.normalize(path.join(path.dirname(relative),spec)));else if(spec.startsWith('three/addons/'))addon(spec.slice(13));
 }
}
for(const file of fs.readdirSync(root).filter(f=>f.endsWith('.js'))){
 for(const match of fs.readFileSync(path.join(root,file),'utf8').matchAll(/['"]three\/addons\/([^'"]+)['"]/g))addon(match[1]);
}
// All current game surface maps are generated from original pixel clusters.
// Legacy PBR provenance is retained, but production no longer downloads photographs.
const sourceFiles=fs.readdirSync(root).filter(f=>/\.(js|css)$/.test(f)).sort();
const releaseId=process.env.GITHUB_SHA?.slice(0,12)||createHash('sha256').update(sourceFiles.map(f=>fs.readFileSync(path.join(root,f),'utf8')).join('\n')).digest('hex').slice(0,12);
let html=fs.readFileSync(path.join(root,'index.html'),'utf8');
html=html.replace(/(<script type="importmap">)([\s\S]*?)(<\/script>)/,(_,a,json,b)=>{const map=JSON.parse(json);for(const f of sourceFiles.filter(f=>f.endsWith('.js')))map.imports['./'+f]='./'+f+'?v='+releaseId;return a+JSON.stringify(map)+b;});
html=html.replace(/src="\.\/client\.js(?:\?v=[^\"]*)?"/,'src="./client.js?v='+releaseId+'"').replace(/href="\.\/style\.css(?:\?v=[^\"]*)?"/,'href="./style.css?v='+releaseId+'"');
fs.writeFileSync(path.join(root,'index.html'),html);
fs.writeFileSync(path.join(root,'build-info.json'),JSON.stringify({version:JSON.parse(fs.readFileSync(path.join(root,'package.json'),'utf8')).version,releaseId,commit:process.env.GITHUB_SHA||'local',three:'0.180.0',peerjs:'1.5.5',addons:[...copied].sort()},null,2)+'\n');
console.log('HOLLOW_PINES_BUILD',JSON.stringify({three:'0.180.0',peerjs:'1.5.5',addons:copied.size}));
