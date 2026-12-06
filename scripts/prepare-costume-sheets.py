#!/usr/bin/env python3
from pathlib import Path
import re
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'app/src/main/res/drawable-nodpi'
POSES = ('awake', 'guide', 'detective', 'settings', 'trophy')
# Each source sheet is a 4 × 3 grid of paired poses. The coordinates below
# register the eye-only blink patches to the matching open-eye image.
SHEETS = {
    'cyber': (1182, 1330, [(161,71),(435,71),(763,71),(1038,71),(123,575),(401,575),(745,561),(1016,563),(166,954),(448,954)], [(87,63),(86,70),(75,62),(76,67),(96,68),(98,74),(87,60),(93,68),(97,57),(82,63)]),
    'blossom': (1448, 1086, [(196,63),(524,61),(906,68),(1269,68),(159,467),(513,467),(882,447),(1247,447),(206,787),(553,787)], [(88,66),(91,74),(84,63),(83,71),(88,63),(85,70),(82,68),(79,75),(82,52),(78,59)]),
    'holiday': (1448, 1086, [(224,66),(568,66),(927,68),(1287,68),(171,449),(531,450),(914,447),(1276,447),(220,759),(565,758)], [(88,65),(91,72),(84,63),(89,72),(93,73),(84,78),(93,63),(95,74),(92,61),(90,66)]),
}

def magick(*args):
    return subprocess.check_output(['magick', *map(str, args)])

def crop_arg(x, y, w, h):
    return f'{w}x{h}+{x}+{y}'

def boundaries(values, count):
    length = len(values)
    result = [0]
    for i in range(1, count):
        target = round(i * length / count)
        radius = round(length / count * .17)
        candidates = range(target - radius, target + radius + 1)
        result.append(min(candidates, key=lambda p: (values[p], abs(p - target))))
    return result + [length]

def sprite_box(source, cell):
    x,y,w,h = cell
    result = magick(source, '-crop', crop_arg(x,y,w,h), '+repage', '-alpha', 'extract', '-threshold', '25%', '-format', '%@', 'info:').decode()
    m = re.fullmatch(r'(\d+)x(\d+)\+(\d+)\+(\d+)', result)
    if m is None: raise ValueError(result)
    bw,bh,bx,by = map(int, m.groups())
    left,top = max(0,bx-4), max(0,by-4)
    return x+left,y+top,min(w,bx+bw+4)-left,min(h,by+bh+4)-top

def eyes(center, local):
    return round(center[0] - 45 + local[0]/2), round(center[1] - 32 + local[1]/2)

def export(id, source):
    w,h,centers,local = SHEETS[id]
    assert magick('identify','-format','%wx%h',source).decode() == f'{w}x{h}'
    ys = boundaries(magick(source,'-alpha','extract','-threshold','25%','-scale',f'1x{h}!','-depth','8','gray:-'),3)
    cells=[]
    for y0,y1 in zip(ys,ys[1:]):
        xs = boundaries(magick(source,'-crop',crop_arg(0,y0,w,y1-y0),'+repage','-alpha','extract','-threshold','25%','-scale',f'{w}x1!','-depth','8','gray:-'),4)
        cells.extend((x0,y0,x1-x0,y1-y0) for x0,x1 in zip(xs,xs[1:]))
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for index, pose in enumerate(POSES):
            x,y,bw,bh=sprite_box(source,cells[index*2]); assert bw>60 and bh>100
            open_frame=tmp/f'{pose}.png'; patch=tmp/f'{pose}-eyes.png'
            magick(source,'-crop',crop_arg(x,y,bw,bh),'+repage',open_frame)
            target=eyes(centers[index*2],local[index*2]); donor=eyes(centers[index*2+1],local[index*2+1]); pw,ph=46,24
            magick(source,'-crop',crop_arg(donor[0]-pw//2,donor[1]-ph//2,pw,ph),'+repage',patch)
            target_x,target_y=target[0]-pw//2-x,target[1]-ph//2-y
            assert 0 <= target_x < bw-pw and 0 <= target_y < bh-ph, (id,pose,target_x,target_y,bw,bh)
            magick(open_frame,'-define','webp:lossless=true',OUT/f'mascot_{id}_{pose}.webp')
            magick(open_frame,patch,'-geometry',f'+{target_x}+{target_y}','-compose','over','-composite','-define','webp:lossless=true',OUT/f'mascot_{id}_{pose}_blink.webp')
        x,y,bw,bh=sprite_box(source,cells[10]); assert bw>60 and bh>100
        magick(source,'-crop',crop_arg(x,y,bw,bh),'+repage','-define','webp:lossless=true',OUT/f'mascot_{id}_sleep.webp')
    print(id, '11 exported sprites; row boundaries', ys)

if __name__ == '__main__':
    if len(sys.argv) != 3 or sys.argv[1] not in SHEETS:
        raise SystemExit('usage: prepare-costume-sheets.py {cyber|blossom|holiday} source.png')
    export(sys.argv[1],Path(sys.argv[2]))
