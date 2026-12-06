#!/usr/bin/env python3
"""Rehydrate the locked instance into an empty directory; do not redistribute jars."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import shutil
import ssl
import tempfile
import urllib.request
from urllib.parse import urlsplit
from concurrent.futures import ThreadPoolExecutor
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
SAFE_OVERLAY = {'config', 'defaultconfigs', 'kubejs', 'resourcepacks', 'shaderpacks', 'options.txt', 'ldlib2'}
OFFICIAL_HOSTS = {'cdn.modrinth.com','edge.forgecdn.net','mediafilez.forgecdn.net','media.forgecdn.net','www.curseforge.com','curseforge.com','cursemaven.com'}
BLOCKED = {'saves', 'playerdata', 'usercache.json', 'usernamecache.json', 'accounts.json',
           'servers.dat', 'command_history.txt', '.env', '.git', '.world-trash', 'logs'}
HEX = set('0123456789abcdef')


def jread(p):
    return json.loads(p.read_bytes())


def good_sha(value):
    return isinstance(value, str) and len(value) == 64 and set(value) <= HEX


def digest(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def safe_rel(name, roots):
    path = PurePosixPath(name)
    if ('\\' in name or '\x00' in name or path.is_absolute() or not path.parts
            or any(v in ('.', '..') or v.lower() in BLOCKED for v in path.parts)
            or path.parts[0] not in roots):
        raise ValueError(f'Rejected archive path: {name}')
    return Path(*path.parts)


def unpack(path, out, roots):
    with ZipFile(path) as f:
        for e in f.infolist():
            rel = safe_rel(e.filename, roots)
            mode = e.external_attr >> 16
            if mode & 0o170000 == 0o120000:
                raise ValueError(f'Symlink forbidden: {e.filename}')
            if e.is_dir():
                (out / rel).mkdir(parents=True, exist_ok=True)
                continue
            (out / rel).parent.mkdir(parents=True, exist_ok=True)
            with f.open(e) as data, (out / rel).open('wb') as dest:
                shutil.copyfileobj(data, dest)


def signed_remote(item):
    desc = item.get('download') or {}
    url = desc.get('url')
    return url if desc.get('status') == 'verified' and isinstance(url, str) and url.startswith('https://') else None


def candidate_sources(item):
    info = item.get('download') or {}
    candidates = ([signed_remote(item)] if signed_remote(item) else []) + list(info.get('candidate_urls') or [])
    urls = []
    for candidate in candidates:
        if isinstance(candidate, dict):
            candidate = candidate.get('url')
        if not isinstance(candidate, str):
            continue
        u = urlsplit(candidate)
        if (u.scheme == 'https' and u.hostname in OFFICIAL_HOSTS and u.username is None
                and u.password is None and u.port in (None, 443) and candidate not in urls):
            urls.append(candidate)
    return urls


class OfficialRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        p = urlsplit(newurl)
        if p.scheme != 'https' or p.hostname not in OFFICIAL_HOSTS or p.username or p.password:
            raise ValueError('Declined redirect outside official distribution hosts')
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def exact_file(item, seed, out, only_local=False):
    name = item['file_name']
    expected = item['sha256']
    filename = PurePosixPath(name)
    if filename.name != name or name in ('.', '..') or '\\' in name or not good_sha(expected):
        raise ValueError(f'Bad filename or hash: {name}')
    src = seed / name if seed else None
    dst = out / name
    if src and src.is_file() and digest(src) == expected:
        shutil.copy2(src, dst)
    else:
        if only_local:
            return name
        opener = urllib.request.build_opener(OfficialRedirect(),
                    urllib.request.HTTPSHandler(context=ssl.create_default_context()))
        for url in candidate_sources(item):
            try:
                req = urllib.request.Request(url, headers={'User-Agent': 'MC-Studio-locked-instance/1.0'})
                with opener.open(req, timeout=35) as r, dst.open('wb') as f:
                    shutil.copyfileobj(r, f)
                if digest(dst) == expected:
                    return None
            except (OSError, ValueError):
                pass
            dst.unlink(missing_ok=True)
        return name
    if digest(dst) != expected:
        raise ValueError(f'SHA-256 mismatch: {name}')
    return None


def archives(project):
    runtime = jread(project / 'runtime.json')
    src = project / runtime['dev_mod']['source_archive']
    if digest(src) != runtime['dev_mod']['sha256']:
        raise ValueError('Custom source checksum mismatch')
    overlay = project / 'config-overlay.zip'
    if digest(overlay) != jread(project / 'config-manifest.json')['overlay_archive_sha256']:
        raise ValueError('Config overlay checksum mismatch')
    return src, overlay


def entries(project):
    mods = jread(project / 'mod-manifest.json')
    config = jread(project / 'config-manifest.json')
    packs = []
    for p in config.get('external_packs', []):
        rel = safe_rel(p['path'], {'resourcepacks', 'shaderpacks'})
        if len(rel.parts) != 2:
            raise ValueError(f'Unexpected pack location: {p["path"]}')
        packs.append({'file_name': rel.name, 'directory': rel.parts[0], 'sha256': p['sha256'],
                      'download': {'url':p.get('download_url'),
                                   'status': 'verified' if p.get('source_verified') else 'unknown'}})
    return mods['jars'], packs


def audit(project):
    src, overlay = archives(project)
    mods, packs = entries(project)
    if len({m['file_name'] for m in mods}) != len(mods) or not mods:
        raise ValueError('Empty or duplicate mod inventory')
    for m in mods + packs:
        if not good_sha(m['sha256']):
            raise ValueError(f'Missing SHA-256: {m["file_name"]}')
    with tempfile.TemporaryDirectory() as t:
        dest = Path(t)
        unpack(src, dest / 'source', {'src'})
        unpack(overlay, dest / 'overlay', SAFE_OVERLAY)
        options = jread(project / 'config-manifest.json')
        for entry in options['files']:
            p = dest / 'overlay' / safe_rel(entry['path'], SAFE_OVERLAY)
            if not p.is_file() or digest(p) != entry['sha256']:
                raise ValueError(f'Overlay file mismatch: {entry["path"]}')
    digest_status = {'mod_jars': len(mods), 'pack_downloads': len(packs),
                     'unverified_downloads': [m['file_name'] for m in mods + packs if not signed_remote(m)],
                     'missing_distribution_url': [m['file_name'] for m in mods + packs if not candidate_sources(m)]}
    print(json.dumps(digest_status, ensure_ascii=False))
    return digest_status


def install(args):
    project = args.project.resolve()
    audit(project)
    mods, packs = entries(project)
    source, overlay = archives(project)
    out = args.destination.resolve()
    out.parent.mkdir(parents=True, exist_ok=True)
    if out.exists():
        raise SystemExit(f'Destination exists, choose a new directory: {out}')
    with tempfile.TemporaryDirectory(prefix='.instance-stage-', dir=out.parent) as tmp:
        stage = Path(tmp) / 'instance'
        for sub in ['mods', 'shaderpacks', 'resourcepacks', 'defaultconfigs', 'native']:
            (stage / sub).mkdir(parents=True)
        unpack(overlay, stage, SAFE_OVERLAY)
        unpack(source, stage / 'native', {'src'})
        for rel in ['build.gradle', 'settings.gradle', 'gradle.properties']:
            shutil.copy2(project / 'native' / rel, stage / 'native' / rel)
        missing = []
        with ThreadPoolExecutor(max_workers=5) as pool:
            work = []
            for m in mods:
                work.append(pool.submit(exact_file, m, args.seed, stage / 'mods', args.offline))
            for p in packs:
                folder = p['directory']
                if folder not in {'shaderpacks', 'resourcepacks'}:
                    raise ValueError(f'Unsupported pack path: {folder}')
                work.append(pool.submit(exact_file, p, args.seed, stage / folder, args.offline))
            for f in work:
                m = f.result()
                if m:
                    missing.append(m)
        if missing:
            raise SystemExit('Missing exact-hash files; none installed: ' + ', '.join(sorted(missing))
                             + '. Supply the required original files via --seed.')
        stage.rename(out)
    print(f'Installed and hash-verified: {out}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--project', type=Path, default=ROOT)
    parser.add_argument('--audit', action='store_true')
    parser.add_argument('--destination', type=Path)
    parser.add_argument('--seed', type=Path, help='Directory of original files unavailable publicly')
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    if args.audit:
        audit(args.project)
    else:
        if args.destination is None:
            parser.error('--destination is required for installation')
        install(args)


if __name__ == '__main__':
    main()
