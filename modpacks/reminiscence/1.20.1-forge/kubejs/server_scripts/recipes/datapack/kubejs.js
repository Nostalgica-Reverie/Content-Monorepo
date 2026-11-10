// priority: 869
// Contributors: omo50
// KubeJS block and item recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Slab, stairs and wall recipes (crafting + stonecutting) for a block made with REMI_createBlockFamily.
  // idSources renames the "_from_<x>_stonecutting" part of a recipe id; the input is always the base block.
  const blockFamily = (folder, base, idSources) => {
    const block = `kubejs:${base}`
    const source = variant => (idSources && idSources[variant]) || base
    event.shaped(`6x ${block}_slab`, ['###'], { '#': block }).merge({ category: 'building' }).id(`kubejs:${folder}/${base}_slab`)
    event.shaped(`4x ${block}_stairs`, ['#  ', '## ', '###'], { '#': block }).merge({ category: 'building' }).id(`kubejs:${folder}/${base}_stairs`)
    event.shaped(`6x ${block}_wall`, ['###', '###'], { '#': block }).id(`kubejs:${folder}/${base}_wall`)
    event.stonecutting(`2x ${block}_slab`, block).id(`kubejs:${folder}/${base}_slab_from_${source('slab')}_stonecutting`)
    event.stonecutting(`${block}_stairs`, block).id(`kubejs:${folder}/${base}_stairs_from_${source('stairs')}_stonecutting`)
    event.stonecutting(`${block}_wall`, block).id(`kubejs:${folder}/${base}_wall_from_${source('wall')}_stonecutting`)
  }

  blockFamily('cobbled_variants/cobbled_andesite', 'cobbled_andesite')
  blockFamily('cobbled_brick_variants/cobbled_andesite_bricks', 'cobbled_andesite_bricks')
  blockFamily('cobbled_variants/cobbled_diorite', 'cobbled_diorite')
  blockFamily('cobbled_brick_variants/cobbled_diorite_bricks', 'cobbled_diorite_bricks')
  blockFamily('cobbled_variants/cobbled_granite', 'cobbled_granite')
  blockFamily('cobbled_brick_variants/cobbled_granite_bricks', 'cobbled_granite_bricks')
  blockFamily('enchanted_bricks', 'enchanted_bricks')
  blockFamily('fieldstone', 'fieldstone')
  blockFamily('fieldstone_bricks', 'fieldstone_bricks')
  blockFamily('fired_variants/fired_bricks', 'fired_bricks')
  blockFamily('fired_variants/fired_cobbled_andesite', 'fired_cobbled_andesite', { slab: 'cobbled_andesite', stairs: 'cobbled_andesite', wall: 'cobbled_andesite' })
  blockFamily('fired_variants/fired_cobbled_deepslate', 'fired_cobbled_deepslate', { wall: 'cobbled_deepslate' })
  blockFamily('fired_variants/fired_cobbled_diorite', 'fired_cobbled_diorite', { slab: 'cobbled_diorite', stairs: 'cobbled_diorite', wall: 'cobbled_diorite' })
  blockFamily('fired_variants/fired_cobbled_granite', 'fired_cobbled_granite', { slab: 'cobbled_granite', stairs: 'cobbled_granite', wall: 'cobbled_granite' })
  blockFamily('fired_variants/fired_cobble', 'fired_cobblestone', { wall: 'cobblestone' })
  blockFamily('fired_variants/fired_fieldstone', 'fired_fieldstone', { slab: 'fieldstone', stairs: 'fieldstone', wall: 'fieldstone' })
  blockFamily('mossy_cobbled_variants/mossy_cobbled_andesite', 'mossy_cobbled_andesite', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_brick_variants/mossy_cobbled_andesite_bricks', 'mossy_cobbled_andesite_bricks', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_variants/mossy_cobbled_deepslate', 'mossy_cobbled_deepslate', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_brick_variants/mossy_cobbled_deepslate_bricks', 'mossy_cobbled_deepslate_bricks', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_variants/mossy_cobbled_diorite', 'mossy_cobbled_diorite', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_brick_variants/mossy_cobbled_diorite_bricks', 'mossy_cobbled_diorite_bricks', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_variants/mossy_cobbled_granite', 'mossy_cobbled_granite', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_cobbled_brick_variants/mossy_cobbled_granite_bricks', 'mossy_cobbled_granite_bricks', { wall: 'mossy_cobblestone' })
  blockFamily('mossy_fired_cobbled_variants/mossy_fired_cobbled_andesite', 'mossy_fired_cobbled_andesite', { wall: 'mossy_cobbled_andesite' })
  blockFamily('mossy_fired_cobbled_variants/mossy_fired_cobbled_deepslate', 'mossy_fired_cobbled_deepslate', { wall: 'mossy_cobbled_deepslate' })
  blockFamily('mossy_fired_cobbled_variants/mossy_fired_cobbled_diorite', 'mossy_fired_cobbled_diorite', { wall: 'mossy_cobbled_diorite' })
  blockFamily('mossy_fired_cobbled_variants/mossy_fired_cobbled_granite', 'mossy_fired_cobbled_granite', { wall: 'mossy_cobbled_granite' })
  blockFamily('mossy_fired_cobbled_variants/mossy_fired_cobble', 'mossy_fired_cobblestone', { wall: 'mossy_cobblestone' })

  // New recipes.
  const fruitCrates = [
    ['cherry', 'kubejs:cherry'],
    ['chestnut', 'kubejs:chestnut'],
    ['cranberry', 'kubejs:cranberries'],
    ['durian', 'kubejs:durian'],
    ['mango', 'kubejs:mango'],
    ['pear', 'kubejs:pear'],
    ['plum', 'kubejs:plum'],
  ]
  fruitCrates.forEach(([fruit, item]) => {
    event.shaped(`kubejs:${fruit}_crate`, [
      '###',
      '###',
      '###',
    ], {
      '#': item,
    }).id(`kubejs:fruit_crates/${fruit}_crate`)
  })
  const crateFruits = [
    'cherry',
    'chestnut',
    'durian',
    'mango',
    'pear',
    'plum',
  ]
  crateFruits.forEach(fruit => {
    event.shapeless(`9x kubejs:${fruit}`, [`kubejs:${fruit}_crate`]).id(`kubejs:fruit_crates/${fruit}_from_crate`)
  })
  event.shaped('aether:neptune_boots', [
    'X X',
    'X X',
  ], {
    X: 'kubejs:aquamarine',
  }).merge({ category: 'equipment' }).id('kubejs:aquamarine_boots')
  event.shaped('aether:neptune_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'kubejs:aquamarine',
  }).merge({ category: 'equipment' }).id('kubejs:aquamarine_chestplate')
  event.shaped('aether:neptune_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'kubejs:aquamarine',
  }).merge({ category: 'equipment' }).id('kubejs:aquamarine_helmet')
  event.shaped('aether:neptune_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'kubejs:aquamarine',
  }).merge({ category: 'equipment' }).id('kubejs:aquamarine_leggings')
  event.shaped('4x kubejs:cobbled_andesite_bricks', [
    'XX',
    'XX',
  ], {
    X: 'kubejs:cobbled_andesite',
  }).id('kubejs:cobbled_brick_variants/cobbled_andesite_bricks/cobbled_andesite_bricks')
  event.stonecutting('kubejs:cobbled_andesite_bricks', 'kubejs:cobbled_andesite').id('kubejs:cobbled_brick_variants/cobbled_andesite_bricks/cobbled_andesite_bricks_from_cobbled_andesite_stonecutting')
  event.shaped('4x kubejs:cobbled_diorite_bricks', [
    'XX',
    'XX',
  ], {
    X: 'kubejs:cobbled_diorite',
  }).id('kubejs:cobbled_brick_variants/cobbled_diorite_bricks/cobbled_diorite_bricks')
  event.stonecutting('kubejs:cobbled_diorite_bricks', 'kubejs:cobbled_diorite').id('kubejs:cobbled_brick_variants/cobbled_diorite_bricks/cobbled_diorite_bricks_from_cobbled_diorite_stonecutting')
  event.shaped('4x kubejs:cobbled_granite_bricks', [
    'XX',
    'XX',
  ], {
    X: 'kubejs:cobbled_granite',
  }).id('kubejs:cobbled_brick_variants/cobbled_granite_bricks/cobbled_granite_bricks')
  event.stonecutting('kubejs:cobbled_granite_bricks', 'kubejs:cobbled_granite').id('kubejs:cobbled_brick_variants/cobbled_granite_bricks/cobbled_granite_bricks_from_cobbled_granite_stonecutting')
  event.smelting('minecraft:andesite', 'kubejs:cobbled_andesite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:cobbled_variants/cobbled_andesite/andesite')
  event.smelting('minecraft:diorite', 'kubejs:cobbled_diorite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:cobbled_variants/cobbled_diorite/diorite')
  event.smelting('minecraft:granite', 'kubejs:cobbled_granite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:cobbled_variants/cobbled_granite/granite')
  event.shaped('kubejs:copper_knife', [
    'm',
    's',
  ], {
    m: 'minecraft:copper_ingot',
    s: 'minecraft:stick',
  }).merge({ category: 'equipment' }).id('kubejs:copper_knife')
  event.shaped('8x kubejs:enchanted_bricks', [
    'XXX',
    'XYX',
    'XXX',
  ], {
    X: 'minecraft:bricks',
    Y: 'aether:ambrosium_shard',
  }).id('kubejs:enchanted_bricks/enchanted_bricks')
  event.shapeless('2x kubejs:fieldstone', [
    'minecraft:cobblestone',
    '#minecraft:diorite',
    '#minecraft:andesite',
    '#minecraft:granite',
  ]).merge({ category: 'building' }).id('kubejs:fieldstone/fieldstone')
  event.shaped('4x kubejs:fieldstone_bricks', [
    'XX',
    'XX',
  ], {
    X: 'kubejs:fieldstone',
  }).id('kubejs:fieldstone_bricks/fieldstone_bricks')
  event.shapeless('9x kubejs:cranberries', [
    'kubejs:cranberry_crate',
  ]).id('kubejs:fruit_crates/cranberry_from_crate')
  event.shaped('kubejs:golden_frog_leg', [
    'mmm',
    'msm',
    'mmm',
  ], {
    m: 'minecraft:gold_ingot',
    s: 'kubejs:frog_leg',
  }).merge({ category: 'equipment' }).id('kubejs:golden_frog_leg')
  event.shaped('kubejs:longbow', [
    'iih',
    'H h',
    'iih',
  ], {
    H: 'minecraft:leather',
    h: 'minecraft:string',
    i: 'minecraft:stick',
  }).id('kubejs:longbow')
  event.shapeless('kubejs:mossy_cobbled_andesite_bricks', [
    'kubejs:cobbled_andesite_bricks',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_andesite_bricks/mossy_cobbled_andesite_bricks_from_moss')
  event.shapeless('kubejs:mossy_cobbled_andesite_bricks', [
    'kubejs:cobbled_andesite_bricks',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_andesite_bricks/mossy_cobbled_andesite_bricks_from_vine')
  event.shapeless('kubejs:mossy_cobbled_deepslate_bricks', [
    'caverns_and_chasms:cobbled_deepslate_bricks',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_deepslate_bricks/mossy_cobbled_deepslate_bricks_from_moss')
  event.shapeless('kubejs:mossy_cobbled_deepslate_bricks', [
    'caverns_and_chasms:cobbled_deepslate_bricks',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_deepslate_bricks/mossy_cobbled_deepslate_bricks_from_vine')
  event.shapeless('kubejs:mossy_cobbled_diorite_bricks', [
    'kubejs:cobbled_diorite_bricks',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_diorite_bricks/mossy_cobbled_diorite_bricks_from_moss')
  event.shapeless('kubejs:mossy_cobbled_diorite_bricks', [
    'kubejs:cobbled_diorite_bricks',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_diorite_bricks/mossy_cobbled_diorite_bricks_from_vine')
  event.shapeless('kubejs:mossy_cobbled_granite_bricks', [
    'kubejs:cobbled_granite_bricks',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_granite_bricks/mossy_cobbled_granite_bricks_from_moss')
  event.shapeless('kubejs:mossy_cobbled_granite_bricks', [
    'kubejs:cobbled_granite_bricks',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_brick_variants/mossy_cobbled_granite_bricks/mossy_cobbled_granite_bricks_from_vine')
  event.shapeless('kubejs:mossy_cobbled_andesite', [
    'kubejs:cobbled_andesite',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_andesite/mossy_cobbled_andesite_from_moss')
  event.shapeless('kubejs:mossy_cobbled_andesite', [
    'kubejs:cobbled_andesite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_andesite/mossy_cobbled_andesite_from_vine')
  event.shapeless('kubejs:mossy_cobbled_deepslate', [
    'minecraft:cobbled_deepslate',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_deepslate/mossy_cobbled_deepslate_from_moss')
  event.shapeless('kubejs:mossy_cobbled_deepslate', [
    'minecraft:cobbled_deepslate',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_deepslate/mossy_cobbled_deepslate_from_vine')
  event.shapeless('kubejs:mossy_cobbled_diorite', [
    'kubejs:cobbled_diorite',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_diorite/mossy_cobbled_diorite_from_moss')
  event.shapeless('kubejs:mossy_cobbled_diorite', [
    'kubejs:cobbled_diorite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_diorite/mossy_cobbled_diorite_from_vine')
  event.shapeless('kubejs:mossy_cobbled_granite', [
    'kubejs:cobbled_granite',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_granite/mossy_cobbled_granite_from_moss')
  event.shapeless('kubejs:mossy_cobbled_granite', [
    'kubejs:cobbled_granite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_cobbled_variants/mossy_cobbled_granite/mossy_cobbled_granite_from_vine')
  event.shapeless('kubejs:mossy_fired_cobblestone', [
    'kubejs:fired_cobblestone',
    'minecraft:vine',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobble/mossy_fired_cobblestone_from_moss')
  event.shapeless('kubejs:mossy_fired_cobblestone', [
    'kubejs:fired_cobblestone',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobblestone').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobble/mossy_fired_cobblestone_from_vine')
  event.shapeless('kubejs:mossy_fired_cobbled_andesite', [
    'kubejs:fired_cobbled_andesite',
    'minecraft:vine',
  ]).group('mossy_fired_cobbled_andesite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_andesite/mossy_fired_cobbled_andesite_from_moss')
  event.shapeless('kubejs:mossy_fired_cobbled_andesite', [
    'kubejs:fired_cobbled_andesite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobbled_andesite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_andesite/mossy_fired_cobbled_andesite_from_vine')
  event.shapeless('kubejs:mossy_fired_cobbled_deepslate', [
    'kubejs:fired_cobbled_deepslate',
    'minecraft:vine',
  ]).group('mossy_fired_cobbled_deepslate').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_deepslate/mossy_fired_cobbled_deepslate_from_moss')
  event.shapeless('kubejs:mossy_fired_cobbled_deepslate', [
    'kubejs:fired_cobbled_deepslate',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobbled_deepslate').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_deepslate/mossy_fired_cobbled_deepslate_from_vine')
  event.shapeless('kubejs:mossy_fired_cobbled_diorite', [
    'kubejs:fired_cobbled_diorite',
    'minecraft:vine',
  ]).group('mossy_fired_cobbled_diorite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_diorite/mossy_fired_cobbled_diorite_from_moss')
  event.shapeless('kubejs:mossy_fired_cobbled_diorite', [
    'kubejs:fired_cobbled_diorite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobbled_diorite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_diorite/mossy_fired_cobbled_diorite_from_vine')
  event.shapeless('kubejs:mossy_fired_cobbled_granite', [
    'kubejs:fired_cobbled_granite',
    'minecraft:vine',
  ]).group('mossy_fired_cobbled_granite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_granite/mossy_fired_cobbled_granite_from_moss')
  event.shapeless('kubejs:mossy_fired_cobbled_granite', [
    'kubejs:fired_cobbled_granite',
    'minecraft:moss_block',
  ]).group('mossy_fired_cobbled_granite').merge({ category: 'building' }).id('kubejs:mossy_fired_cobbled_variants/mossy_fired_cobbled_granite/mossy_fired_cobbled_granite_from_vine')
  event.shaped('kubejs:nether_wart_block', [
    '##',
    '##',
  ], {
    '#': 'minecraft:nether_wart',
  }).merge({ category: 'building' }).id('kubejs:nether_wart_block')
  event.shapeless('4x minecraft:nether_wart', [
    'kubejs:nether_wart_block',
  ]).merge({ category: 'building' }).id('kubejs:nether_wart_from_nether_wart_block')
  event.shaped('aether:valkyrie_axe', [
    'XX',
    'X#',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_axe')
  event.shaped('aether:valkyrie_boots', [
    'X X',
    'X X',
  ], {
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_boots')
  event.shaped('aether:valkyrie_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_chestplate')
  event.shaped('aether:valkyrie_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_helmet')
  event.shaped('aether:valkyrie_hoe', [
    'XX',
    ' #',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_hoe')
  event.shaped('aether:valkyrie_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_leggings')
  event.shaped('aether:valkyrie_pickaxe', [
    'XXX',
    ' # ',
    ' # ',
  ], {
    '#': 'minecraft:stick',
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_pickaxe')
  event.shaped('aether:valkyrie_shovel', [
    'X',
    '#',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_shovel')
  event.shaped('aether:valkyrie_lance', [
    'X',
    'X',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'kubejs:pearl',
  }).merge({ category: 'equipment' }).id('kubejs:pearl_sword')
  event.shaped('4x kubejs:planked_stone', [
    '#$',
    '$#',
  ], {
    '#': '#forge:cobblestone',
    '$': '#minecraft:planks',
  }).merge({ category: 'building' }).id('kubejs:planked_stone')
  event.smelting('kubejs:smooth_andesite', 'minecraft:andesite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:smooth_stone_variants/smooth_andesite/smooth_andesite')
  event.shaped('6x kubejs:smooth_andesite_slab', [
    '###',
  ], {
    '#': 'kubejs:smooth_andesite',
  }).merge({ category: 'building' }).id('kubejs:smooth_stone_variants/smooth_andesite/smooth_andesite_slab')
  event.stonecutting('2x kubejs:smooth_andesite_slab', 'kubejs:smooth_andesite').id('kubejs:smooth_stone_variants/smooth_andesite/smooth_andesite_slab_from_smooth_andesite_andesitecutting')
  event.smelting('kubejs:smooth_deepslate', 'minecraft:deepslate').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:smooth_stone_variants/smooth_deepslate/smooth_deepslate')
  event.shaped('6x kubejs:smooth_deepslate_slab', [
    '###',
  ], {
    '#': 'kubejs:smooth_deepslate',
  }).merge({ category: 'building' }).id('kubejs:smooth_stone_variants/smooth_deepslate/smooth_deepslate_slab')
  event.stonecutting('2x kubejs:smooth_deepslate_slab', 'kubejs:smooth_deepslate').id('kubejs:smooth_stone_variants/smooth_deepslate/smooth_deepslate_slab_from_smooth_deepslate_deepslatecutting')
  event.smelting('kubejs:smooth_diorite', 'minecraft:diorite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:smooth_stone_variants/smooth_diorite/smooth_diorite')
  event.shaped('6x kubejs:smooth_diorite_slab', [
    '###',
  ], {
    '#': 'kubejs:smooth_diorite',
  }).merge({ category: 'building' }).id('kubejs:smooth_stone_variants/smooth_diorite/smooth_diorite_slab')
  event.stonecutting('2x kubejs:smooth_diorite_slab', 'kubejs:smooth_diorite').id('kubejs:smooth_stone_variants/smooth_diorite/smooth_diorite_slab_from_smooth_diorite_dioritecutting')
  event.smelting('kubejs:smooth_granite', 'minecraft:granite').xp(0.1).cookingTime(200).merge({ category: 'blocks' }).id('kubejs:smooth_stone_variants/smooth_granite/smooth_granite')
  event.shaped('6x kubejs:smooth_granite_slab', [
    '###',
  ], {
    '#': 'kubejs:smooth_granite',
  }).merge({ category: 'building' }).id('kubejs:smooth_stone_variants/smooth_granite/smooth_granite_slab')
  event.stonecutting('2x kubejs:smooth_granite_slab', 'kubejs:smooth_granite').id('kubejs:smooth_stone_variants/smooth_granite/smooth_granite_slab_from_smooth_granite_granitecutting')
  event.shaped('kubejs:sturdy_andesite', [
    'CCC',
    'CCC',
    'CCC',
  ], {
    C: 'kubejs:cobbled_andesite',
  }).id('kubejs:sturdy_stone_variants/sturdy_andesite/sturdy_andesite')
  event.shapeless('9x kubejs:cobbled_andesite', [
    'kubejs:sturdy_andesite',
  ]).id('kubejs:sturdy_stone_variants/sturdy_andesite/sturdy_andesite_decompress')
  event.shaped('kubejs:sturdy_deepslate', [
    'CCC',
    'CCC',
    'CCC',
  ], {
    C: 'minecraft:cobbled_deepslate',
  }).id('kubejs:sturdy_stone_variants/sturdy_deepslate/sturdy_deepslate')
  event.shapeless('9x minecraft:cobbled_deepslate', [
    'kubejs:sturdy_deepslate',
  ]).id('kubejs:sturdy_stone_variants/sturdy_deepslate/sturdy_deepslate_decompress')
  event.shaped('kubejs:sturdy_diorite', [
    'CCC',
    'CCC',
    'CCC',
  ], {
    C: 'kubejs:cobbled_diorite',
  }).id('kubejs:sturdy_stone_variants/sturdy_diorite/sturdy_diorite')
  event.shapeless('9x kubejs:cobbled_diorite', [
    'kubejs:sturdy_diorite',
  ]).id('kubejs:sturdy_stone_variants/sturdy_diorite/sturdy_diorite_decompress')
  event.shaped('kubejs:sturdy_granite', [
    'CCC',
    'CCC',
    'CCC',
  ], {
    C: 'kubejs:cobbled_granite',
  }).id('kubejs:sturdy_stone_variants/sturdy_granite/sturdy_granite')
  event.shapeless('9x kubejs:cobbled_granite', [
    'kubejs:sturdy_granite',
  ]).id('kubejs:sturdy_stone_variants/sturdy_granite/sturdy_granite_decompress')
})
