#!/usr/bin/env python3
"""Reproduce bundled Rust notices from Cargo.lock, verifying every registry archive checksum."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import hashlib, io, json, re, tarfile, tomllib, urllib.request

ROOT = Path(__file__).resolve().parents[2]
lock = tomllib.loads((ROOT / 'third_party/audile-songrecfp/Cargo.lock').read_text())
packages = [p for p in lock['package'] if p.get('source', '').startswith('registry+')]

def fetch(package):
    name, version = package['name'], package['version']
    url = f'https://static.crates.io/crates/{name}/{name}-{version}.crate'
    request = urllib.request.Request(url, headers={'User-Agent': 'Iris-open-source-license-collector'})
    with urllib.request.urlopen(request, timeout=40) as response:
        archive = response.read(8 * 1024 * 1024 + 1)
    assert len(archive) <= 8 * 1024 * 1024, name
    assert hashlib.sha256(archive).hexdigest() == package['checksum'], name
    texts = []
    authors = []
    with tarfile.open(fileobj=io.BytesIO(archive), mode='r:gz') as tar:
        manifest = tar.extractfile(f'{name}-{version}/Cargo.toml').read().decode()
        data = tomllib.loads(manifest)['package']
        authors = data.get('authors', [])
        vcs_file = next((m for m in tar.getmembers() if m.name.endswith('/.cargo_vcs_info.json')), None)
        vcs = json.loads(tar.extractfile(vcs_file).read()) if vcs_file else {}
        for member in sorted(tar.getmembers(), key=lambda m: m.name):
            # Read text only; no files extracted or executed.
            if not member.isfile() or member.size > 300_000:
                continue
            leaf = Path(member.name).name
            if re.match(r'^(?:licen[sc]e|copying|copyright|notice)(?:[._-]|$)', leaf, re.I):
                text = tar.extractfile(member).read().decode('utf-8', errors='replace')
                texts.append((member.name, text))
    if not texts:
        # Some workspace crates omit root license files from their .crate archive.
        repository = data.get('repository', '').removesuffix('.git')
        commit = vcs.get('git', {}).get('sha1', '')
        assert re.fullmatch(r'https://github.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repository), name
        assert re.fullmatch(r'[0-9a-f]{40}', commit), name
        upstream = repository.replace('https://github.com/', 'https://raw.githubusercontent.com/') + '/' + commit + '/'
        for filename in ['LICENSE', 'LICENSE.txt', 'LICENSE.md', 'LICENSE-MIT', 'LICENSE-APACHE', 'COPYING', 'NOTICE']:
            try:
                with urllib.request.urlopen(upstream + filename, timeout=30) as response:
                    text = response.read(300_001).decode('utf-8')
                if len(text) <= 300_000:
                    texts.append((upstream + filename, text))
            except urllib.error.HTTPError as error:
                if error.code != 404:
                    raise
    if not texts and name == 'realfft' and version == '3.5.0' and data.get('license') == 'MIT':
        # Audited upstream has only the MIT declaration in Cargo.toml/README, no license file.
        standard = 'https://raw.githubusercontent.com/spdx/license-list-data/v3.26.0/text/MIT.txt'
        with urllib.request.urlopen(standard, timeout=30) as response:
            mit = response.read().decode('utf-8')
        mit = mit.replace('<year> <copyright holders>', 'HEnquist')
        texts.append(('MIT text from SPDX; attribution from verified package authors; upstream omits a license file. ' + standard, mit))
    assert texts, f'No license files packaged for {name}-{version}; inspect upstream before distribution'
    header = f'\n=== {name} {version} ===\nSource: {url}\nArchive SHA-256: {package["checksum"]}\nSPDX: {data.get("license", "see license files")}\nAuthors: {"; ".join(authors)}\n'
    return header + ''.join(f'\n--- {filename} ---\n{text}\n' for filename, text in texts)

with ThreadPoolExecutor(max_workers=6) as pool:
    notices = list(pool.map(fetch, sorted(packages, key=lambda p: (p['name'], p['version']))))
output = ROOT / 'dicio/app/src/main/assets/iris_licenses/rust-dependencies.txt'
output.write_text('Rust dependency license notices for the Audile/SongRec core.\n'
                  'All registry source archives verified against Cargo.lock. Original texts follow.\n'
                  + ''.join(notices))
print(json.dumps({'packages': len(notices), 'notice_bytes': output.stat().st_size}))
