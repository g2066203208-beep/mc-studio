"""Download pinned, licensed surface maps and verify every byte before publishing."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import urllib.request

root=Path(__file__).resolve().parent.parent/'assets'/'pbr'
sources=json.loads((root/'sources.json').read_text())
def acquire(item):
    target=root/item['file']
    expected=item['sha256']
    if target.exists() and hashlib.sha256(target.read_bytes()).hexdigest()==expected:
        return target.name
    url=item['url']
    if not url.startswith('https://dl.polyhaven.org/file/ph-assets/Textures/'):
        raise ValueError('Unrecognized surface asset origin')
    error=None
    for attempt in range(2):
        try:
            with urllib.request.urlopen(url,timeout=40) as response:
                data=response.read()
            if len(data)!=item['bytes'] or hashlib.sha256(data).hexdigest()!=expected:
                raise ValueError('Pinned surface hash mismatch: '+target.name)
            if not data.startswith(b'\xff\xd8'):
                raise ValueError('Surface is not a JPEG: '+target.name)
            tmp=target.with_suffix('.download');tmp.write_bytes(data);tmp.replace(target)
            return target.name
        except Exception as exc:
            error=exc
    raise RuntimeError('Unable to prepare '+target.name) from error
with ThreadPoolExecutor(max_workers=4) as executor:
    for name in executor.map(acquire,sources):
        print('VERIFIED_SURFACE',name)
