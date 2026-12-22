"""Export Reefmaw's water and land poses from its editable Blockbench model."""

import argparse
import base64
import json
import math
from pathlib import Path
import re
import struct

FACES = {
    'north': (3, 2, 1, 0), 'south': (6, 7, 4, 5),
    'east': (2, 6, 5, 1), 'west': (7, 3, 0, 4),
    'up': (7, 6, 2, 3), 'down': (0, 1, 5, 4),
}
SPINE_NAME = re.compile(r'(?:neck|body|tail)_(\d+)$')


def rotate_about(point, pivot, degrees):
    x, y, z = (coordinate - origin for coordinate, origin in zip(point, pivot))
    a, b, c = (math.radians(value) for value in degrees)
    y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
    x, z = x * math.cos(b) + z * math.sin(b), -x * math.sin(b) + z * math.cos(b)
    x, y = x * math.cos(c) - y * math.sin(c), x * math.sin(c) + y * math.cos(c)
    return tuple(coordinate + origin for coordinate, origin in zip((x, y, z), pivot))


def normal(quad):
    p, q, r = quad[:3]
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


def animation(name):
    if name == 'head':
        return 1
    if name == 'lower_jaw':
        return 2
    if name.startswith('swimming_fin_'):
        return 3 if name.endswith('_-1') else 4
    if name.startswith('dorsal_sail_'):
        return 5
    if name == 'tail_fluke':
        return 6
    return 0


def export(model, assets):
    elements = {item['uuid']: item for item in model['elements']}
    groups = {item['uuid']: item for item in model['groups']}
    roots = model['outliner']
    if len(roots) != 1 or len(model['textures']) != 1:
        raise ValueError('Expected one root group and one embedded texture')
    root = roots[0]
    origin = groups[root['uuid']]['origin']
    width, height = (model['resolution'][key] for key in ('width', 'height'))

    chain = []
    for node in root['children']:
        if not isinstance(node, dict):
            continue
        group = groups[node['uuid']]
        marker = SPINE_NAME.fullmatch(group['name'])
        if marker:
            chain.append((int(marker[1]), group, node))
    chain.sort(key=lambda item: item[0])
    if not chain or [entry[0] for entry in chain] != list(range(1, len(chain) + 1)):
        raise ValueError('Expected consecutively numbered neck, body and tail parts')

    land_spine = {}
    distance = 0.0
    previous = chain[0][1]['origin']
    for _, group, node in chain:
        pivot = group['origin']
        distance += math.dist(previous, pivot)
        previous = pivot
        belly = next(elements[child] for child in node['children']
                     if isinstance(child, str) and elements[child]['name'] == 'ventral_scute')
        floor = pivot[1] - belly['from'][1]
        land_spine[group['uuid']] = (floor, distance)
    middle = distance * 0.5

    def posed(point, transforms):
        for pose in transforms:
            point = rotate_about(point, pose.get('origin', (0,0,0)), pose.get('rotation', (0,0,0)))
        return point

    def water(point):
        return tuple((value - anchor) / 16 for value, anchor in zip(point, origin))

    def land(point, spine):
        pivot = spine['origin']
        x, y, z = rotate_about(point, pivot, (-spine['rotation'][0], 0, 0))
        floor, station = land_spine[spine['uuid']]
        # Taper clearance into the spine so the jaw and forked tail clear flat ground.
        neck_clearance = 40.0 * max(0.0, 1.0 - station / 84.0)
        tail_clearance = 46.0 * max(0.0, 1.0 - (distance - station) / 92.0)
        return ((x - pivot[0]) / 16, (y - pivot[1] + floor + neck_clearance + tail_clearance) / 16,
                (z - pivot[2] + (station - middle) * 0.86) / 16)

    channels = [(0, -1, (0, 0, 0), (0, 0, 0), [])]

    def walk(node, parents, current, spine):
        if isinstance(node, dict):
            group = groups[node['uuid']]
            if group['uuid'] in land_spine:
                spine = group
            elif group['name'] == 'tail_fluke':
                spine = chain[-1][1]
            kind = animation(group['name'])
            if kind:
                pivot = posed(group['origin'], parents)
                channels.append((kind, current, water(pivot), land(pivot, spine), []))
                current = len(channels) - 1
            for child in node['children']:
                walk(child, [group, *parents], current, spine)
            return

        cube = elements[node]
        points = [posed(point, [cube, *parents]) for point in corners(cube)]
        wet = [water(point) for point in points]
        dry = [land(point, spine) for point in points]
        vertices = channels[current][4]
        for face, indices in FACES.items():
            wet_quad = [wet[index] for index in indices]
            dry_quad = [dry[index] for index in indices]
            wet_normal, dry_normal = normal(wet_quad), normal(dry_quad)
            u0, v0, u1, v1 = cube['faces'][face]['uv']
            texcoords = [(u0,v0), (u1,v0), (u1,v1), (u0,v1)]
            for a, b, (u,v) in zip(wet_quad, dry_quad, texcoords):
                vertices.append((*a, *b, u / width, v / height, *wet_normal, *dry_normal))

    walk(root, [], 0, chain[0][1])
    mesh = assets / 'mesh' / 'leviathan.bin'
    hitboxes = assets / 'mesh' / 'hitboxes.bin'
    skin = assets / 'textures' / 'entity' / 'reefmaw.png'
    mesh.parent.mkdir(parents=True, exist_ok=True)
    skin.parent.mkdir(parents=True, exist_ok=True)

    with mesh.open('wb') as destination:
        destination.write(struct.pack('>4sI', b'RFM3', len(channels)))
        for kind, parent, wet, dry, vertices in channels:
            destination.write(struct.pack('>ii6fI', kind, parent, *wet, *dry, len(vertices)))
            for vertex in vertices:
                destination.write(struct.pack('>14f', *vertex))

    # Boxes overlap lengthwise, so an exposed spine can be hit along its length.
    skull = next(group for group in groups.values() if group['name'] == 'head')
    skull_point = posed((0, 261, 5), [skull])
    boxes = [(water(skull_point), land(skull_point, chain[0][1]), 8.0, 7.0)]
    for _, group, node in chain[::2]:
        flank = next(elements[child] for child in node['children']
                     if isinstance(child, str) and elements[child]['name'] == 'flanks')
        span = [(b-a)/16 for a,b in zip(flank['from'], flank['to'])]
        center = group['origin']
        boxes.append((water(center), land(center, group), max(span[0],3.6), max(span[1]+1.3,2.6)))
    with hitboxes.open('wb') as destination:
        destination.write(struct.pack('>4sI', b'RFH1', len(boxes)))
        for wet, dry, box_width, box_height in boxes:
            destination.write(struct.pack('>8f', *wet, *dry, box_width, box_height))

    header, png = model['textures'][0]['source'].split(',', 1)
    if header != 'data:image/png;base64':
        raise ValueError('Expected an embedded PNG texture')
    skin.write_bytes(base64.b64decode(png, validate=True))
    quads = sum(len(channel[4]) for channel in channels) // 4
    print(f'Exported {quads} quads, {len(channels)} animation parts, and {len(boxes)} hitboxes')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('bbmodel', type=Path)
    parser.add_argument('--assets', type=Path, default=Path('src/main/resources/assets/reefmaw'))
    args = parser.parse_args()
    export(json.loads(args.bbmodel.read_text(encoding='utf-8')), args.assets)
