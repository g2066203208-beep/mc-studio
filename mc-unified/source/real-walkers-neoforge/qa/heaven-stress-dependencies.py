#!/usr/bin/env python3
"""Download upstream release files to the ephemeral QA client, never commit binaries."""
import hashlib, json, pathlib, sys, urllib.request, urllib.parse, time
from concurrent.futures import ThreadPoolExecutor
root=pathlib.Path(sys.argv[1]); game=pathlib.Path(sys.argv[2]); evidence=pathlib.Path(sys.argv[3])
for d in ('mods','resourcepacks','shaderpacks','config'):
    (game/d).mkdir(parents=True,exist_ok=True)
evidence.mkdir(parents=True,exist_ok=True)
cloud=root/'projects/instance-cloud-20261206'
base=json.loads((cloud/'mod-manifest.json').read_text())['jars']
packs=json.loads((cloud/'config-manifest.json').read_text())['external_packs']
lock={}
def get(url):
    for i in range(3):
        try:
            req=urllib.request.Request(url,headers={'User-Agent':'mc-studio-heaven-qa/1.0 (GitHub Actions)'})
            with urllib.request.urlopen(req,timeout=90) as f: return f.read()
        except Exception:
            if i==2: raise
            time.sleep(2**i)
def api(path): return json.loads(get('https://api.modrinth.com/v2/'+path))
def fetch(name,url,dest,hashes,release):
    if pathlib.Path(name).name!=name: raise ValueError(name)
    if urllib.parse.urlsplit(url).hostname not in ('cdn.modrinth.com','edge.forgecdn.net','mediafilez.forgecdn.net','media.forgecdn.net'): raise ValueError(url)
    b=get(url)
    for algo,h in hashes.items():
        if hashlib.new(algo,b).hexdigest()!=h: raise ValueError('Hash mismatch: '+name)
    (game/dest/name).write_bytes(b)
    lock[name]={'release':release,'url':url,'sha256':hashlib.sha256(b).hexdigest(),'sha512':hashlib.sha512(b).hexdigest(),'directory':dest}
    print('DOWNLOADED',name,flush=True)
    return name
# Explicit minimal client stack, plus its external required dependencies from the existing exact manifest.
ids={'create','aeronautics','sable','iris','sodium','simulated','ponder','flywheel','architectury','curios'}
chosen=set()
while True:
    before=len(chosen)
    for entry in base:
        allmods=entry.get('mods',[])+[m for j in entry.get('embedded_jars',[]) for m in j.get('mods',[])]
        if not ids.intersection(m.get('id') for m in allmods): continue
        chosen.add(entry['file_name'])
        for m in allmods:
            ids.update(d['modId'] for d in m.get('dependencies',[]) if d.get('type')=='required' or d.get('mandatory') is True)
    if len(chosen)==before: break
with ThreadPoolExecutor(max_workers=5) as pool:
    jobs=[]
    for entry in base:
        if entry['file_name'] not in chosen: continue
        jobs.append(pool.submit(fetch,entry['file_name'],entry['download']['url'],'mods',{'sha256':entry['sha256']},'existing exact manifest'))
    for j in jobs:j.result()
p=next(p for p in packs if 'ComplementaryReimagined_r5.10.zip' in p['path'])
fetch(pathlib.Path(p['path']).name,p['download_url'],'shaderpacks',{'sha256':p['sha256']},'locked r5.10')
loaded_projects=set()
def install_version(v,dest='mods',expected=None):
    project=v['project_id']
    if project in loaded_projects:
        if expected and expected not in lock: raise ValueError('Version conflict: '+expected)
        return
    if '1.21.1' not in v['game_versions']: raise ValueError('Wrong game version '+v['id'])
    if dest=='mods' and 'neoforge' not in v['loaders']: raise ValueError('Wrong loader '+v['id'])
    f=next((f for f in v['files'] if f['filename']==expected),None) if expected else next((f for f in v['files'] if f['primary']),v['files'][0])
    if not f: raise ValueError('Exact file missing '+str(expected))
    loaded_projects.add(project)
    fetch(f['filename'],f['url'],dest,f['hashes'],v['id'])
    for d in v.get('dependencies',[]):
        if d['dependency_type']!='required' or not d.get('project_id') and not d.get('version_id'): continue
        if d.get('project_id') in loaded_projects: continue
        if d.get('version_id'): dv=api('version/'+d['version_id'])
        else: dv=select(d['project_id'],dest)
        install_version(dv,dest)
def select(project,dest='mods',filename=None):
    args={'game_versions':json.dumps(['1.21.1']),'loaders':json.dumps(['neoforge' if dest=='mods' else 'minecraft'])}
    vs=api('project/'+project+'/version?'+urllib.parse.urlencode(args))
    if filename:
        vs=[v for v in vs if any(f['filename']==filename for f in v['files'])]
    else:
        if project=='gedNE4y2': return api('version/HJZB6bmA')
        vs=[v for v in vs if v['version_type']=='release'] or vs
    if not vs: raise ValueError('No compatible upstream version: '+project+' '+str(filename))
    return vs[0]
# Exact existing compile-time versions.
for slug,version,name in [
    ('better-combat','VhIOvcXP','bettercombat-neoforge-2.4.0+1.21.1.jar'),
    ('better-mob-combat-reimagined','K621pNoE','better_mob_combat_reimagined-1.1.22.jar'),
    ('entitytexturefeatures',None,'entity_texture_features-7.2.9-1.21-neoforge.jar'),
    ('entity-model-features',None,'entity_model_features-3.3.16-1.21-neoforge.jar'),
    ('emf-compat-core','upzqIWB0','emf_compat_core_neoforge_1.21.1_2.4.0.jar'),
]:
    v=api('version/'+version) if version else select(slug,filename=name)
    install_version(v,expected=name)
# Author's CurseForge release; exact known SHA-1 from release inventory.
name='touch_n_motion_neoforge_1.21.1_1.0.5.jar'
fetch(name,'https://mediafilez.forgecdn.net/files/9524/859/'+name,'mods',{'sha1':'888c6175492105f4df7be86ad5bc0fb65332064e'},'CurseForge file 9524859')
install_version(select('fresh-animations','resourcepacks'),'resourcepacks')
install_version(api('version/eqPgdlCz'),'resourcepacks')
(evidence/'runtime-lock.json').write_text(json.dumps(lock,indent=2)+'\n')
names=[n for n,v in lock.items() if v['directory']=='resourcepacks']
names.sort(key=lambda x: 'detail' in x.lower())
(game/'options.txt').write_text('version:3955\nonboardAccessibility:false\nguiScale:2\nfullscreen:false\nrenderDistance:8\nsimulationDistance:6\nmaxFps:30\npauseOnLostFocus:false\nresourcePacks:'+json.dumps(['vanilla']+['file/'+n for n in names])+'\nincompatibleResourcePacks:'+json.dumps(['file/'+n for n in names])+'\n')
(game/'config/iris.properties').write_text('enableShaders=true\nshaderPack=ComplementaryReimagined_r5.10.zip\n')
print('HEAVEN_STACK_READY',len(lock))
