// priority: 873
// Contributors: omo50
// Deep Aether recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('4x deep_aether:aseterite', [
    'AB',
    'BA',
  ], {
    A: 'aether:holystone',
    B: 'minecraft:amethyst_shard',
  }).id('deep_aether:aseterite')
  event.shaped('deep_aether:gravitite_ring', [
    ' # ',
    '% %',
    ' % ',
  ], {
    '#': 'kubejs:meteorite_ingot',
    '%': 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('deep_aether:gravitite_ring')
  event.shapeless('minecraft:magenta_dye', [
    'deep_aether:golden_flower',
  ]).id('deep_aether:orange_dye_from_golden_flower')
  event.shapeless('minecraft:magenta_dye', ['deep_aether:echaisy']).id('deep_aether:purple_dye_from_echaisy')
  event.shapeless('minecraft:red_dye', [
    'deep_aether:radiant_orchid',
  ]).id('deep_aether:purple_dye_from_radiant_orchid')
  event.shaped('4x deep_aether:clorite', [
    'AB',
    'BA',
  ], {
    A: 'minecraft:lapis_lazuli',
    B: 'aether:holystone',
  }).id('deep_aether:raw_clorite')
  event.shapeless('minecraft:yellow_dye', ['deep_aether:sky_tulips']).id('deep_aether:red_dye_from_sky_tulips')
  event.blasting('minecraft:emerald', 'deep_aether:skyjade_ore').xp(0.5).cookingTime(100).id('deep_aether:skjyade_from_blasting')
  event.smelting('minecraft:emerald', 'deep_aether:skyjade_ore').xp(1.0).cookingTime(200).id('deep_aether:skyjade')
  event.shaped('deep_aether:skyjade_axe', [
    '##',
    '#/',
    ' /',
  ], {
    '#': 'minecraft:emerald',
    '/': '#forge:rods/wooden',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_axe')
  event.shaped('deep_aether:skyjade_boots', [
    '# #',
    '# #',
  ], {
    '#': 'minecraft:emerald',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_boots')
  event.shaped('deep_aether:skyjade_chestplate', [
    '# #',
    '###',
    '###',
  ], {
    '#': 'minecraft:emerald',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_chestplate')
  event.shaped('deep_aether:skyjade_helmet', [
    '###',
    '# #',
  ], {
    '#': 'minecraft:emerald',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_helmet')
  event.shaped('deep_aether:skyjade_hoe', [
    '##',
    ' /',
    ' /',
  ], {
    '#': 'minecraft:emerald',
    '/': '#forge:rods/wooden',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_hoe')
  event.shaped('deep_aether:skyjade_leggings', [
    '###',
    '# #',
    '# #',
  ], {
    '#': 'minecraft:emerald',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_leggings')
  event.shaped('deep_aether:skyjade_pickaxe', [
    '###',
    ' / ',
    ' / ',
  ], {
    '#': 'minecraft:emerald',
    '/': '#forge:rods/wooden',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_pickaxe')
  event.shaped('deep_aether:skyjade_ring', [
    ' # ',
    '# #',
    ' # ',
  ], {
    '#': 'minecraft:emerald',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_ring')
  event.shaped('deep_aether:skyjade_shovel', [
    '#',
    '/',
    '/',
  ], {
    '#': 'minecraft:emerald',
    '/': '#forge:rods/wooden',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_shovel')
  event.shaped('deep_aether:skyjade_sword', [
    '#',
    '#',
    '/',
  ], {
    '#': 'minecraft:emerald',
    '/': '#forge:rods/wooden',
  }).merge({ category: 'equipment' }).id('deep_aether:skyjade_sword')

  // New recipes.
  const stonecutting = [
    ['aseterite_pillar_from_aseterite', 'kubejs:aseterite_pillar', 'deep_aether:aseterite'],
    ['chiseled_aseterite_from_aseterite', 'kubejs:chiseled_aseterite', 'deep_aether:aseterite'],
    ['chiseled_clorite_from_clorite', 'kubejs:chiseled_clorite', 'deep_aether:clorite'],
    ['clorite_bricks_from_clorite', 'kubejs:clorite_bricks', 'deep_aether:clorite'],
    ['clorite_bricks_from_polished_clorite', 'kubejs:clorite_bricks', 'deep_aether:polished_clorite'],
    ['clorite_bricks_slab_from_clorite_bricks', '2x kubejs:clorite_bricks_slab', 'kubejs:clorite_bricks'],
    ['clorite_bricks_slab_from_clorite', '2x kubejs:clorite_bricks_slab', 'deep_aether:clorite'],
    ['clorite_bricks_slab_from_polished_clorite', '2x kubejs:clorite_bricks_slab', 'deep_aether:polished_clorite'],
    ['clorite_bricks_stairs_from_clorite_bricks', 'kubejs:clorite_bricks_stairs', 'kubejs:clorite_bricks'],
    ['clorite_bricks_stairs_from_clorite', 'kubejs:clorite_bricks_stairs', 'deep_aether:clorite'],
    ['clorite_bricks_stairs_from_polished_clorite', 'kubejs:clorite_bricks_stairs', 'deep_aether:polished_clorite'],
    ['clorite_bricks_wall_from_clorite_bricks', 'kubejs:clorite_bricks_wall', 'kubejs:clorite_bricks'],
    ['clorite_bricks_wall_from_clorite', 'kubejs:clorite_bricks_wall', 'deep_aether:clorite'],
    ['clorite_bricks_wall_from_polished_clorite', 'kubejs:clorite_bricks_wall', 'deep_aether:polished_clorite'],
  ]
  stonecutting.forEach(([name, output, input]) => {
    event.stonecutting(output, input).id(`deep_aether:${name}_stonecutting`)
  })
  event.shaped('deep_aether:aercloud_necklace', [
    '###',
    '# #',
    ' a ',
  ], {
    '#': 'minecraft:string',
    a: 'aether:blue_aercloud',
  }).merge({ category: 'equipment' }).id('deep_aether:aercloud_necklace')
  event.shaped('deep_aether:aerwhale_saddle', [
    '###',
    'AaA',
  ], {
    '#': 'minecraft:leather',
    A: 'minecraft:amethyst_shard',
    a: 'kubejs:valkyrie_feather',
  }).merge({ category: 'equipment' }).id('deep_aether:aerwhale_saddle')
  event.shaped('kubejs:aseterite_pillar', [
    'A',
    'A',
  ], {
    A: 'deep_aether:polished_aseterite_slab',
  }).id('deep_aether:aseterite_pillar')
  event.shaped('4x kubejs:clorite_bricks', [
    'AA',
    'AA',
  ], {
    A: 'deep_aether:polished_clorite',
  }).id('deep_aether:clorite_bricks')
  event.shaped('6x kubejs:clorite_bricks_slab', [
    '###',
  ], {
    '#': 'kubejs:clorite_bricks',
  }).merge({ category: 'building' }).id('deep_aether:clorite_bricks_slab')
  event.shaped('4x kubejs:clorite_bricks_stairs', [
    '#  ',
    '## ',
    '###',
  ], {
    '#': 'kubejs:clorite_bricks',
  }).merge({ category: 'building' }).id('deep_aether:clorite_bricks_stairs')
  event.shaped('6x kubejs:clorite_bricks_wall', [
    '###',
    '###',
  ], {
    '#': 'kubejs:clorite_bricks',
  }).id('deep_aether:clorite_bricks_wall')
  event.shaped('deep_aether:medal_of_honor', [
    ' # ',
    '# #',
    ' a ',
  ], {
    '#': 'kubejs:pearl',
    a: 'kubejs:valkyrie_feather',
  }).merge({ category: 'equipment' }).id('deep_aether:medallion_of_honor')
  event.shaped('deep_aether:slider_eye', [
    ' # ',
    '#a#',
    ' # ',
  ], {
    '#': 'aether:carved_stone',
    a: 'kubejs:slider_rubble',
  }).merge({ category: 'equipment' }).id('deep_aether:slider_fragment')
})
