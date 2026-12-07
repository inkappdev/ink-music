#!/usr/bin/env python3
"""The radio page's dotted world: Natural Earth's 110m land (public domain) as a grid of 0/1, equirectangular,
lon -180..180, lat 84..-58, one char a dot. `python3 tools/world_dots.py land.geojson > desktop/src/main/resources/world-dots.txt`"""
import json, sys
COLS, LAT_N, LAT_S = 180, 84.0, -58.0
ROWS = round(COLS * (LAT_N - LAT_S) / 360)
polys = []
for f in json.load(open(sys.argv[1]))["features"]:
    g = f["geometry"]
    for p in (g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]):
        polys.append(p)  # [outer, holes...]

def inside(ring, x, y):
    c = False; j = len(ring) - 1
    for i in range(len(ring)):
        xi, yi = ring[i][:2]; xj, yj = ring[j][:2]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi: c = not c
        j = i
    return c

for r in range(ROWS):
    lat = LAT_N - (r + .5) * (LAT_N - LAT_S) / ROWS
    row = ""
    for c in range(COLS):
        lon = -180 + (c + .5) * 360 / COLS
        row += "#" if any(inside(p[0], lon, lat) and not any(inside(h, lon, lat) for h in p[1:]) for p in polys) else "."
    print(row)
