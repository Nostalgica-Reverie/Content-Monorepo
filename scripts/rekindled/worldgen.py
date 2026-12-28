"""World-generation fixes, one call per title update.

In rekindled.py, at the end of the per-TU loop (after spawns()):
    worldgen.fix(t, lambda rel: <merged JSON of data/rel or None>, lambda rel, d: wr(D + rel, d), <biome ids>)
The ids are printed when this file is run; beware of reading a biome this has already changed.
Run on its own it reads the packs as they are and writes fix/datapack-tuN/data/...
"""
import copy

M = 'minecraft:'
AIR = {"type": M + "matching_blocks", "blocks": [M + "air", M + "cave_air", M + "void_air"]}
TO_FLOOR = {"type": M + "environment_scan", "direction_of_search": "down", "max_steps": 32, "target_condition": {"type": M + "not", "predicate": AIR}}
SPREAD, BIOME = {"type": M + "in_square"}, {"type": M + "biome"}
SURFACE = {"type": M + "heightmap", "heightmap": "WORLD_SURFACE_WG"}
ONTO_GROUND = {"type": M + "random_offset", "xz_spread": 0, "y_spread": -1}
# Lakes start 8 blocks back, as they used to; vanilla's reach past the loaded chunks and crash when it checks for ice
LAKE_SPREAD = [SPREAD, {"type": M + "random_offset", "xz_spread": -8, "y_spread": 0}]
count = lambda n: {"type": M + "count", "count": n}
rarity = lambda n: {"type": M + "rarity_filter", "chance": n}
height = lambda h: {"type": M + "height_range", "height": h}
uniform = lambda a, b: {"type": M + "uniform", "min_inclusive": {"absolute": a}, "max_inclusive": {"absolute": b}}
biased = lambda a, b: {"type": M + "biased_to_bottom", "min_inclusive": {"absolute": a}, "max_inclusive": {"absolute": b}, "inner": 8}

BLOCK = ['moderner_beta:patch_dandelion_2', 'moderner_beta:patch_dandelion_3', 'moderner_beta:patch_dandelion_4', 'moderner_beta:patch_poppy',
         'moderner_beta:patch_grass_taiga_1', 'rekindled:patch_grass_2', 'moderner_beta:patch_grass_plains_10', 'moderner_beta:patch_grass_rainforest_10',
         'moderner_beta:patch_brown_mushroom', 'moderner_beta:patch_red_mushroom']
DROP = {M + x for x in ('flower_default flower_plains flower_swamp forest_flowers patch_berry_common patch_berry_rare patch_grass_badlands '
                        'patch_grass_forest patch_grass_normal patch_grass_plain patch_grass_taiga patch_grass_taiga_2 patch_tall_grass_2 '
                        'brown_mushroom_normal red_mushroom_normal').split()} | set(BLOCK)
# Lakes left villages alone. Villages are built just before them, so a lake looks for their blocks in the 16x8x16 it would fill.
VILLAGE_BLOCKS = [M + x for x in 'cobblestone cobblestone_stairs cobblestone_wall oak_planks oak_log oak_stairs oak_fence gravel farmland glass_pane smooth_stone_slab bookshelf'.split()]
CLEAR_OF_VILLAGES = {"type": M + "block_predicate_filter", "predicate": {"type": M + "not", "predicate": {"type": M + "any_of", "predicates": [
    {"type": M + "matching_blocks", "offset": [x, y, z], "blocks": "#rekindled:village_blocks"} for y in range(-4, 4) for x in range(0, 16, 3) for z in range(0, 16, 3)]}}}
LAKES = ['rekindled:lake_water_surface', 'rekindled:lake_water_underground', 'rekindled:lake_lava', 'rekindled:lake_lava_high']


def plants(t, biome, had):
    """What Beta 1.7.3 to 1.0's decorator put in each biome, in the order of BLOCK."""
    name = biome.split(':')[1]
    out = {'moderner_beta:patch_brown_mushroom', 'moderner_beta:patch_red_mushroom'}
    if t < 5:
        out |= {f for f in had if 'dandelion' in f or 'patch_poppy' in f or 'patch_grass_taiga_1' in f or f.endswith('_10')}
        if name in ('beta_forest', 'beta_seasonal_forest'): out.add('rekindled:patch_grass_2')
        return [f for f in BLOCK if f in out]
    if 'mushroom' in name: return [f for f in BLOCK if f in out]
    plains, desert, swamp = name.endswith('plains') and 'ice' not in name and 'snowy' not in name, name == 'desert', 'swamp' in name
    if not desert:
        out.add('moderner_beta:patch_grass_plains_10' if plains else 'rekindled:patch_grass_2' if name == 'forest' else 'moderner_beta:patch_grass_taiga_1')
    if not swamp and not desert:
        out.add('moderner_beta:patch_dandelion_3' if plains else 'moderner_beta:patch_dandelion_2')
        if t >= 6: out.add('moderner_beta:patch_poppy')
    return [f for f in BLOCK if f in out]


def fix(t, read, write, biomes):
    placed = lambda id_, feature, *mods: write(id_.replace(':', '/worldgen/placed_feature/') + '.json', {"feature": feature, "placement": list(mods)})

    # Lakes: water 1 in 4 chunks at any height, dropping to the ground if it starts in the air; lava 1 in 8, mostly deep
    write('rekindled/worldgen/configured_feature/lake_water.json', {"type": M + "lake", "config": {
        "fluid": {"type": M + "simple_state_provider", "state": {"Name": M + "water", "Properties": {"level": "0"}}},
        "barrier": {"type": M + "simple_state_provider", "state": {"Name": M + "air"}}}})
    over = lambda **k: {"type": M + "surface_relative_threshold_filter", "heightmap": "WORLD_SURFACE_WG", **k}
    dry = [CLEAR_OF_VILLAGES] if t >= 5 else []
    placed('rekindled:lake_water_surface', 'rekindled:lake_water', rarity(4), *LAKE_SPREAD, height(uniform(0, 127)), over(min_inclusive=0), SURFACE, ONTO_GROUND, BIOME, *dry)
    placed('rekindled:lake_water_underground', 'rekindled:lake_water', rarity(4), *LAKE_SPREAD, height(uniform(0, 127)), over(max_inclusive=-1), TO_FLOOR, BIOME)
    # rand(rand(120) + 8), cut at 64: above that only one in ten was kept
    low = [{"data": uniform(0, min(n, 64) - 1), "weight": round(1000 * min(n, 64) / n)} for n in range(12, 128, 8)]
    share = sum(min(n, 64) / n for n in range(8, 128)) / 120
    placed('rekindled:lake_lava', M + 'lake_lava', rarity(round(8 / share)), *LAKE_SPREAD, height({"type": M + "weighted_list", "distribution": low}), TO_FLOOR, BIOME)
    placed('rekindled:lake_lava_high', M + 'lake_lava', rarity(round(80 / (1 - share))), *LAKE_SPREAD, SURFACE, ONTO_GROUND, BIOME, *dry)

    placed('rekindled:patch_grass_2', 'moderner_beta:patch_grass', count(2), SPREAD, SURFACE, BIOME)
    placed(M + 'patch_cactus_desert', M + 'patch_cactus', count(10), SPREAD, height(uniform(0, 127)), BIOME)
    placed(M + 'monster_room', M + 'monster_room', count(8), SPREAD, height(uniform(0, 127)), BIOME)
    placed(M + 'monster_room_deep', M + 'monster_room', count(0))
    placed(M + 'spring_water', M + 'spring_water', count(50), SPREAD, height(biased(0, 127)), BIOME)
    up = 2 if t < 5 else 0
    ore = lambda name, feature, n, top: placed(M + name, feature, count(n), SPREAD, height(uniform(up, top + up)), BIOME)
    ore('ore_dirt', M + 'ore_dirt', 20, 127)
    ore('ore_gravel', M + 'ore_gravel', 10, 127)
    if t < 5:
        ore('ore_coal_lower', M + 'ore_coal', 20, 127)
        ore('ore_iron_middle', M + 'ore_iron', 20, 63)
        ore('ore_gold', M + 'ore_gold', 2, 31)
        ore('ore_redstone', M + 'ore_redstone', 8, 15)
        ore('ore_diamond', 'moderner_beta:ore_diamond_old', 1, 15)
        clay = (SPREAD, height(uniform(0, 127)), BIOME)
        placed('moderner_beta:ore_clay', 'moderner_beta:ore_clay', rarity(4) if t == 1 else count(10), *clay)
    placed(M + 'ore_lapis', M + 'ore_lapis', count(1), SPREAD, height({"type": M + "trapezoid", "min_inclusive": {"absolute": up}, "max_inclusive": {"absolute": 30 + up}}), BIOME)

    for id_ in biomes:
        rel = id_.replace(':', '/worldgen/biome/') + '.json'
        d = copy.deepcopy(read(rel)); f = d['features']
        while len(f) < 11: f.append([])
        f[1] = LAKES + [x for x in f[1] if 'lake' not in x]
        f[9] = [x for x in f[9] if x not in DROP] + plants(t, id_, f[9])
        if id_ in (M + 'frozen_ocean', M + 'frozen_river'): d['effects']['water_color'] = 4159204
        if id_ == 'moderner_beta:late_beta_taiga': d['temperature'] = 0.14
        write(rel, d)

    # Village roads lie on the ground under water; the plank bridges came in 1.10
    if t >= 5:
        write('rekindled/tags/block/village_blocks.json', {"values": VILLAGE_BLOCKS})
        # Classic Villages' own settings, apart from the step
        write('minecraft/worldgen/structure/village_plains.json', {
            "type": M + "jigsaw", "biomes": "#minecraft:has_structure/village_plains", "start_pool": M + "village/plains/spawn_offset", "size": 4,
            "max_distance_from_center": 80, "project_start_to_heightmap": "WORLD_SURFACE", "start_height": {"absolute": 0},
            "terrain_adaptation": "none", "use_expansion_hack": False, "spawn_overrides": {}, "step": "lakes"})
        write('minecraft/worldgen/processor_list/village_plains_streets.json', {"processors": [
            {"processor_type": M + "gravity", "heightmap": "OCEAN_FLOOR_WG", "offset": -1},
            {"processor_type": M + "block_ignore", "blocks": [{"Name": M + "barrier"}]}]})

    # Nether: beaches at 60 to 65 rather than at the lava, no gravel veins (1.16), no hidden lava (1.5)
    for rel in ('minecraft/worldgen/biome/nether_wastes.json', 'rekindled/worldgen/biome/flat_nether.json'):
        d = copy.deepcopy(read(rel))
        if d:
            d['features'] = [[x for x in s if x not in (M + 'ore_gravel_nether', M + 'spring_closed')] for s in d['features']]
            write(rel, d)
    n = copy.deepcopy(read('minecraft/worldgen/noise_settings/nether.json'))
    n['surface_rule']['sequence'][3:] = nether_surface()
    write('minecraft/worldgen/noise_settings/nether.json', n)


def nether_surface():
    block = lambda b: {"type": M + "block", "result_state": {"Name": M + b}}
    when = lambda c, r: {"type": M + "condition", "if_true": c, "then_run": r}
    floor = lambda deep: {"type": M + "stone_depth", "offset": 0, "add_surface_depth": deep, "secondary_depth_range": 0, "surface_type": "floor"}
    above = lambda y: {"type": M + "y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": True}
    noise = lambda n: {"type": M + "noise_threshold", "noise": M + n, "min_threshold": -0.012, "max_threshold": 1.7976931348623157e308}
    between = lambda a, b, r: when(above(a), when({"type": M + "not", "invert": above(b + 1)}, r))
    return [when(floor(True), between(60, 65, when(noise('soul_sand_layer'), block('soul_sand')))),
            when(floor(False), between(63, 65, when(noise('gravel_layer'), block('gravel')))),
            block('netherrack')]


if __name__ == '__main__':
    import json, os, re, sys
    here = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, os.path.dirname(here))
    from res import layers, load
    for t in (1, 3, 5, 7, 9):
        L = layers(t); out = f'{here}/datapack-tu{t}/data/'
        jar = {f[len('data/moderner_beta/worldgen/biome/'):-5] for f in L[1].ls() if f.startswith('data/moderner_beta/worldgen/biome/')}
        used = set(re.findall(r'"((?:minecraft|moderner_beta):[a-z0-9_/]+)"', json.dumps(load(L, f'rekindled/moderner_beta/settings_preset/tu{t}.json')['biomeSettings'])))
        own = {b.replace('/worldgen/biome/', ':')[5:-5] for b in L[5].ls() if '/worldgen/biome/' in b and '/tags/' not in b}
        ids = sorted(b for b in used | own if (b.split(':')[1] in jar if b.startswith('moderner') else load(L, b.replace(':', '/worldgen/biome/') + '.json'))
                     and b not in ('minecraft:nether_wastes', 'rekindled:flat_nether'))
        def write(rel, d):
            os.makedirs(os.path.dirname(out + rel), exist_ok=True)
            with open(out + rel, 'w') as f: json.dump(d, f, indent=2)
        fix(t, lambda rel: load(L, rel), write, ids)
        print(t, len(ids), ' '.join(ids))
