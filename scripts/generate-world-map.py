"""Build the offline map asset from Natural Earth as packaged by QGIS (public domain)."""
import json
import sys
from pathlib import Path
from osgeo import ogr

ogr.UseExceptions()
source = ogr.Open(sys.argv[1] if len(sys.argv) > 1 else '/usr/share/qgis/resources/data/world_map.gpkg')
layer = source.GetLayerByName('countries')
countries = []
for feature in layer:
    code = feature.GetField('iso_a2')
    if code == 'AQ':
        continue
    geometry = feature.GetGeometryRef().SimplifyPreserveTopology(0.18)
    polygons = []
    largest = None
    for polygon in ([geometry] if geometry.GetGeometryName() == 'POLYGON' else geometry):
        if polygon.GetGeometryName() != 'POLYGON':
            continue
        if largest is None or polygon.GetArea() > largest.GetArea():
            largest = polygon.Clone()
        rings = []
        for ring in polygon:
            coords = [[round(x, 3), round(y, 3)] for x, y, *_ in ring.GetPoints()]
            if len(coords) >= 4:
                rings.append(coords)
        if rings:
            polygons.append(rings)
    if not polygons or largest is None:
        continue
    center = largest.PointOnSurface()
    countries.append({'code': code, 'name': feature.GetField('name'), 'center': [round(center.GetX(), 3), round(center.GetY(), 3)], 'polygons': polygons})
path = Path(__file__).resolve().parents[1] / 'app/src/main/assets/world-map.json'
path.parent.mkdir(parents=True, exist_ok=True)
path.write_text(json.dumps(countries, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
print(f'{len(countries)} map features, {path.stat().st_size} bytes')
