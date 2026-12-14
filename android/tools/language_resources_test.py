#!/usr/bin/env python3
"""Check all localized string, array and plural entries against the Spanish resources."""
from pathlib import Path
import collections
import re
import xml.etree.ElementTree as ET

RES = Path(__file__).resolve().parents[1] / "res"
TOKEN = re.compile(r"%(?:[0-9]+\$)?[sdf%]")


def catalogue(folder):
    result = {}
    for file in sorted(folder.glob("*.xml")):
        for node in ET.parse(file).getroot():
            if node.tag not in ("string", "string-array", "plurals"):
                continue
            key = (node.tag, node.attrib["name"])
            if key in result:
                raise ValueError(f"{file}: duplicate {key}")
            leaves = {}
            for pos, entry in enumerate(list(node) or [node]):
                value = "".join(entry.itertext()).strip()
                if not value:
                    raise ValueError(f"{file}: empty {key}")
                leaves[entry.get("quantity", pos)] = collections.Counter(TOKEN.findall(value))
            result[key] = leaves
    return result


default = catalogue(RES / "values")
italian = catalogue(RES / "values-it")
mismatch = [key for key in default.keys() | italian.keys() if default.get(key) != italian.get(key)]
if mismatch:
    raise SystemExit(f"es/it resource or placeholder mismatch: {sorted(mismatch)}")
print(f"{len(default)} matching resources and {sum(map(len, default.values()))} text entries")
