#!/usr/bin/env python3
"""Ensure the local model, NLU contract and routing from the pinned brain/v1 base are unchanged."""
from pathlib import Path
import hashlib,json
root=Path(__file__).resolve().parents[1]
manifest=json.loads((root/'docs/brain-v1-inputs.json').read_text())
for path,digest in manifest['files'].items():
    assert hashlib.sha256((root/path).read_bytes()).hexdigest()==digest,path
source=(root/'app/src/main/java/app/iris/assistant/Assistant.kt').read_text()
for start,record in manifest['assistant_sections'].items():
    a=source.index(start);b=source.index(record['end'],a)
    assert hashlib.sha256(source[a:b].encode()).hexdigest()==record['sha256'],start
print(f"brain/v1 {manifest['base'][:8]}: {len(manifest['files'])} files and {len(manifest['assistant_sections'])} local routing sections unchanged")
