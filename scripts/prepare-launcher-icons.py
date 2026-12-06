#!/usr/bin/env python3
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = Path(sys.argv[1]) if len(sys.argv) > 1 else root / 'artwork/icons/portrait-grid.png'
destination = root / 'app/src/main/res/drawable-nodpi'
width, height = map(int, subprocess.check_output(['magick', 'identify', '-format', '%w %h', str(source)]).split())
ids = ('cyber', 'blossom', 'holiday', 'mono', 'dawn', 'midnight', 'sunset')
for n, icon in enumerate(ids):
    column, row = n % 4, n // 4
    left, right = round(column * width / 4), round((column + 1) * width / 4)
    top, bottom = round(row * height / 2), round((row + 1) * height / 2)
    side = min(right - left, bottom - top)
    x, y = left + (right - left - side) // 2, top + (bottom - top - side) // 2
    subprocess.run(['magick', str(source), '-crop', f'{side}x{side}+{x}+{y}', '+repage', '-resize', '512x512!', '-quality', '90', str(destination / f'icon_{icon}.webp')], check=True)
