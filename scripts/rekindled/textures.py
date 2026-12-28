# Textures the console changed along the way, cut from the texture sheet of the Java version each one matches
import struct, zlib
from sources import old_file

SHEETS = {'block': 'terrain.png', 'item': 'gui/items.png'}
WOOL = {'black': (1, 7), 'gray': (2, 7), 'red': (1, 8), 'pink': (2, 8), 'green': (1, 9), 'lime': (2, 9), 'brown': (1, 10), 'yellow': (2, 10),
        'blue': (1, 11), 'light_blue': (2, 11), 'purple': (1, 12), 'magenta': (2, 12), 'cyan': (1, 13), 'orange': (2, 13), 'light_gray': (1, 14)}
# {first title update: Java version}, then {texture: (column, row)}
GROUPS = [
    ({1: 'b1.6.6', 3: '1.0'}, 'block', {
        'stone': (1, 0), 'dirt': (2, 0), 'grass_block_side': (3, 0), 'grass_block_top': (0, 0), 'oak_planks': (4, 0), 'sand': (2, 1),
        'iron_block': (6, 1), 'gold_block': (7, 1), 'diamond_block': (8, 1), 'spawner': (1, 4), 'glowstone': (9, 6)}),
    ({1: 'b1.6.6', 3: '1.0', 9: '1.3.2'}, 'block', {'gravel': (3, 1)}),
    ({1: 'b1.6.6', 3: '1.2.5'}, 'block', {'oak_sapling': (15, 0)}),
    ({1: 'b1.6.6', 9: '1.2.5'}, 'block', {'sandstone': (0, 12), **{f'{k}_wool': v for k, v in WOOL.items()}}),
    ({1: 'b1.6.6'}, 'block', {'repeater': (3, 8), 'repeater_on': (3, 9)}),
    ({1: 'b1.6.6', 9: '1.3.2'}, 'item', {
        'flint': (6, 0), 'coal': (7, 0), 'charcoal': (7, 0), 'diamond': (7, 3), 'repeater': (6, 5), 'oak_boat': (8, 8), 'bone_meal': (15, 11),
        'red_dye': (14, 5), 'green_dye': (14, 6), 'cocoa_beans': (14, 7)}),
    ({1: 'b1.6.6', 3: 'b1.8.1'}, 'item', {'porkchop': (7, 5), 'cooked_porkchop': (8, 5)}),
    ({5: 'b1.8.1'}, 'item', {'beef': (9, 6), 'cooked_beef': (10, 6), 'chicken': (9, 7), 'cooked_chicken': (10, 7)}),
]
NAMES = {f'{kind}/{name}.png' for _, kind, names in GROUPS for name in names}


def pixels(png):
    width, height, depth, colour, _, _, interlace = struct.unpack('>IIBBBBB', png[16:29])
    if (depth, colour, interlace) != (8, 6, 0):
        raise SystemExit('the texture sheet is not plain RGBA')
    at, data = 8, b''
    while at < len(png):
        size, kind = struct.unpack('>I4s', png[at:at + 8])
        data += png[at + 8:at + 8 + size] if kind == b'IDAT' else b''
        at += size + 12
    raw, stride, rows, above = zlib.decompress(data), width * 4, [], bytes(width * 4)
    for y in range(height):
        kind, row = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride) if kind else ():
            left, up, corner = (row[i - 4] if i > 3 else 0), above[i], (above[i - 4] if i > 3 else 0)
            nearest = min((left, up, corner), key=lambda v: abs(left + up - corner - v))
            row[i] = (row[i] + (0, left, up, (left + up) // 2, nearest)[kind]) & 255
        rows.append(bytes(row))
        above = row
    return rows


def encode(rows):
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    header = struct.pack('>IIBBBBB', len(rows[0]) // 4, len(rows), 8, 6, 0, 0, 0)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header) + chunk(b'IDAT', zlib.compress(b''.join(b'\0' + r for r in rows))) + chunk(b'IEND', b'')


sheets = {}


def era(update):
    for releases, kind, names in GROUPS:
        release = next((releases[u] for u in sorted(releases, reverse=True) if u <= update), None)
        if release is None:
            continue
        if (release, kind) not in sheets:
            sheets[release, kind] = pixels(old_file(release, SHEETS[kind]))
        for name, (column, row) in names.items():
            tile = [r[column * 64:column * 64 + 64] for r in sheets[release, kind][row * 16:row * 16 + 16]]
            yield f'{kind}/{name}.png', encode(tile)
