#!/usr/bin/env python3
"""Regenerate Android PNG resources from the bundled pinned Flat Remix SVG sources.

Requires CairoSVG. No network access is needed; source paths and upstream commit
are recorded in third_party/flat-remix/icons.json and resolved.json.
"""
from pathlib import Path
import json
import cairosvg

root = Path(__file__).resolve().parents[1]
source = root / 'third_party/flat-remix'
manifest = json.loads((source / 'icons.json').read_text())
output = root / 'app/src/main/res/drawable-nodpi'
output.mkdir(exist_ok=True)
for name, path in manifest['icons'].items():
    size = 96 if '/symbolic/' in path else 192
    cairosvg.svg2png(bytestring=(source / f'{name}.svg').read_bytes(),
                    write_to=str(output / f'kali_{name}.png'),
                    output_width=size, output_height=size)
print(f"Rendered {len(manifest['icons'])} Flat Remix icons")
