"""Convert the editable Reefmaw Blockbench project to the mod's runtime assets."""

import argparse
import base64
import json
import math
from pathlib import Path
import struct

FACES = {
    'north': (3, 2, 1, 0),
    'south': (6, 7, 4, 5),
    'east': (2, 6, 5, 1),
    'west': (7, 3, 0, 4),
    'up': (7, 6, 2, 3),
    'down': (0, 1, 5, 4),
}
MAGIC = b'RFM1'


def rotate_about(point, pivot, degrees):
    x, y, z = (coordinate - origin for coordinate, origin in zip(point, pivot))
    a, b, c = (math.radians(value) for value in degrees)
    y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
    x, z = x * math.cos(b) + z * math.sin(b), -x * math.sin(b) + z * math.cos(b)
    x, y = x * math.cos(c) - y * math.sin(c), x * math.sin(c) + y * math.cos(c)
    return tuple(coordinate + origin for coordinate, origin in zip((x, y, z), pivot))


def normal(points):
    p, q, r = points[:3]
    a, b, c = (right - left for left, right in zip(p, q))
    x, y, z = (right - left for left, right in zip(p, r))
    cross = b*z - c*y, c*x - a*z, a*y - b*x
    magnitude = math.hypot(*cross)
    if magnitude == 0:
        raise ValueError('Degenerate cuboid face')
    return tuple(value / magnitude for value in cross)


def corners(cube):
    x, y, z = cube['from']
    X, Y, Z = cube['to']
    return [(x,y,z), (X,y,z), (X,Y,z), (x,Y,z),
            (x,y,Z), (X,y,Z), (X,Y,Z), (x,Y,Z)]


def export(model, assets):
    elements = {item['uuid']: item for item in model['elements']}
    groups = {item['uuid']: item for item in model['groups']}
    roots = model['outliner']
    if len(roots) != 1 or len(model['textures']) != 1:
        raise ValueError('Expected the single-root Reefmaw project with one texture')
    origin = groups[roots[0]['uuid']]['origin']
    width = model['resolution']['width']
    height = model['resolution']['height']
    vertices = []

    def walk(node, parents):
        if isinstance(node, dict):
            for child in node['children']:
                walk(child, [groups[node['uuid']], *parents])
            return
        cube = elements[node]
        if cube.get('type') != 'cube':
            raise ValueError(f"Unexpected geometry type for {cube['name']}")
        points = []
        for point in corners(cube):
            for transform in [cube, *parents]:
                point = rotate_about(point, transform.get('origin', (0,0,0)),
                                     transform.get('rotation', (0,0,0)))
            points.append(tuple((value - anchor) / 16 for value, anchor in zip(point, origin)))

        for face, indices in FACES.items():
            quad = [points[index] for index in indices]
            direction = normal(quad)
            u0, v0, u1, v1 = cube['faces'][face]['uv']
            uv = [(u0,v0), (u1,v0), (u1,v1), (u0,v1)]
            for point, (u,v) in zip(quad, uv):
                vertices.append((*point, u / width, v / height, *direction))

    for root in roots:
        walk(root, [])
    mesh = assets / 'mesh' / 'leviathan.bin'
    skin = assets / 'textures' / 'entity' / 'reefmaw.png'
    mesh.parent.mkdir(parents=True, exist_ok=True)
    skin.parent.mkdir(parents=True, exist_ok=True)
    with mesh.open('wb') as destination:
        destination.write(MAGIC)
        destination.write(struct.pack('>I', len(vertices)))
        for vertex in vertices:
            destination.write(struct.pack('>8f', *vertex))
    header, png = model['textures'][0]['source'].split(',', 1)
    if header != 'data:image/png;base64':
        raise ValueError('Expected an embedded PNG texture')
    skin.write_bytes(base64.b64decode(png, validate=True))
    print(f'Exported {len(vertices) // 4} textured quads')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('bbmodel', type=Path)
    parser.add_argument('--assets', type=Path, default=Path('src/main/resources/assets/reefmaw'))
    args = parser.parse_args()
    export(json.loads(args.bbmodel.read_text(encoding='utf-8')), args.assets)
