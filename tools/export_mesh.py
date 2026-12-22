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
MAGIC = b'RFM2'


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
    # A channel carries the baked geometry and the world-space pivot for one animated part.
    channels = [(0, -1, (0, 0, 0), [])]

    def transform(point, parents):
        for pose in parents:
            point = rotate_about(point, pose.get('origin', (0,0,0)),
                                 pose.get('rotation', (0,0,0)))
        return tuple((value - anchor) / 16 for value, anchor in zip(point, origin))

    def animation(name):
        if name == 'head':
            return 1
        if name == 'lower_jaw':
            return 2
        if name.startswith('swimming_fin_'):
            return 3 if name.endswith('_-1') else 4
        if name.startswith('dorsal_sail_'):
            return 5
        if name.startswith('tail_') and name.rsplit('_', 1)[1].isdigit():
            return 6
        if name == 'tail_fluke':
            return 6
        return 0

    def walk(node, parents, current):
        if isinstance(node, dict):
            group = groups[node['uuid']]
            kind = animation(group['name'])
            if kind:
                index = len(channels)
                channels.append((kind, current, transform(group['origin'], parents), []))
                current = index
            for child in node['children']:
                walk(child, [group, *parents], current)
            return
        cube = elements[node]
        if cube.get('type') != 'cube':
            raise ValueError(f"Unexpected geometry type for {cube['name']}")
        points = [transform(point, [cube, *parents]) for point in corners(cube)]
        vertices = channels[current][3]

        for face, indices in FACES.items():
            quad = [points[index] for index in indices]
            direction = normal(quad)
            u0, v0, u1, v1 = cube['faces'][face]['uv']
            uv = [(u0,v0), (u1,v0), (u1,v1), (u0,v1)]
            for point, (u,v) in zip(quad, uv):
                vertices.append((*point, u / width, v / height, *direction))

    for root in roots:
        walk(root, [], 0)
    mesh = assets / 'mesh' / 'leviathan.bin'
    skin = assets / 'textures' / 'entity' / 'reefmaw.png'
    mesh.parent.mkdir(parents=True, exist_ok=True)
    skin.parent.mkdir(parents=True, exist_ok=True)
    with mesh.open('wb') as destination:
        destination.write(MAGIC)
        destination.write(struct.pack('>I', len(channels)))
        for kind, parent, pivot, vertices in channels:
            destination.write(struct.pack('>ii3fI', kind, parent, *pivot, len(vertices)))
            for vertex in vertices:
                destination.write(struct.pack('>8f', *vertex))
    header, png = model['textures'][0]['source'].split(',', 1)
    if header != 'data:image/png;base64':
        raise ValueError('Expected an embedded PNG texture')
    skin.write_bytes(base64.b64decode(png, validate=True))
    print(f'Exported {sum(len(part[3]) for part in channels) // 4} textured quads across {len(channels)} parts')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('bbmodel', type=Path)
    parser.add_argument('--assets', type=Path, default=Path('src/main/resources/assets/reefmaw'))
    args = parser.parse_args()
    export(json.loads(args.bbmodel.read_text(encoding='utf-8')), args.assets)
