#!/usr/bin/env python3
"""Offline cloud/voice translation, placeholder and XML uniqueness check; Android resources are authoritative."""
from pathlib import Path
from collections import Counter
import re
import xml.etree.ElementTree as E

root = Path(__file__).resolve().parents[1] / 'app/src/main/res'
collections = ('strings_cloud.xml', 'strings_voice.xml')
expected = {name: {x.get('name'): x.text or '' for x in E.parse(root / 'values' / name).getroot() if x.get('translatable') != 'false'} for name in collections}
locales = [d for d in root.glob('values*') if (d / 'strings.xml').exists()]
for directory in locales:
    for name, source in expected.items():
        path = directory / name
        translated = {x.get('name'): x.text or '' for x in E.parse(path).getroot()}
        assert source.keys() <= translated.keys(), (path, source.keys() - translated.keys())
        for key, value in source.items():
            placeholders = lambda s: sorted(re.findall(r'%\d+\$[sd]', s))
            assert translated[key].strip(), (path, key)
            assert placeholders(value) == placeholders(translated[key]), (path, key)
    names = Counter((e.tag, e.get('name')) for f in directory.glob('*.xml') for e in E.parse(f).getroot() if e.get('name'))
    assert not [k for k, v in names.items() if v > 1], (directory, names)
print(f'{sum(map(len, expected.values()))} translated cloud/voice strings x {len(locales)} locales; placeholders/XML/resources verified')
