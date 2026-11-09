#!/usr/bin/env python3
"""Offline check of the translatable cloud settings collection, placeholders, and XML uniqueness."""
from pathlib import Path
from collections import Counter
import re
import xml.etree.ElementTree as E

root = Path(__file__).resolve().parents[1] / 'app/src/main/res'
source = E.parse(root / 'values/strings_cloud.xml').getroot()
expected = {x.get('name'): x.text or '' for x in source if x.get('translatable') != 'false'}
locales = [d for d in root.glob('values*') if (d / 'strings.xml').exists()]
for directory in locales:
    path = directory / 'strings_cloud.xml'
    translated = {x.get('name'): x.text or '' for x in E.parse(path).getroot()}
    assert expected.keys() <= translated.keys(), (path, expected.keys() - translated.keys())
    for key, value in expected.items():
        placeholders = lambda s: sorted(re.findall(r'%\d+\$[sd]', s))
        assert translated[key].strip(), (path, key)
        assert placeholders(value) == placeholders(translated[key]), (path, key)
    names = Counter((e.tag, e.get('name')) for f in directory.glob('*.xml') for e in E.parse(f).getroot() if e.get('name'))
    assert not [k for k, v in names.items() if v > 1], (directory, names)
print(f'{len(expected)} translated strings x {len(locales)} locales; placeholders/XML/resources verified')
