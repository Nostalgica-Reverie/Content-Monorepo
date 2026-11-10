// priority: 868
// Contributors: omo50
// Vanilla recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  const trimTemplates = [
    ['coast', 'minecraft:cobblestone'],
    ['dune', 'minecraft:sandstone'],
    ['eye', 'kubejs:fieldstone'],
    ['host', 'minecraft:terracotta'],
    ['raiser', 'minecraft:terracotta'],
    ['rib', 'minecraft:netherrack'],
    ['sentry', 'minecraft:cobblestone'],
    ['shaper', 'minecraft:terracotta'],
    ['silence', 'minecraft:cobbled_deepslate'],
    ['snout', 'minecraft:blackstone'],
    ['spire', 'minecraft:bricks'],
    ['tide', 'minecraft:prismarine'],
    ['vex', 'minecraft:cobblestone'],
    ['ward', 'minecraft:cobbled_deepslate'],
    ['wayfinder', 'minecraft:terracotta'],
    ['wild', 'minecraft:mossy_cobblestone'],
  ]
  trimTemplates.forEach(([pattern, block]) => {
    event.shaped(`2x minecraft:${pattern}_armor_trim_smithing_template`, [
      'C#C',
      'CSC',
      'C#C',
    ], {
      '#': 'minecraft:emerald',
      C: block,
      S: `minecraft:${pattern}_armor_trim_smithing_template`,
    }).id(`minecraft:${pattern}_armor_trim_smithing_template`)
  })
  event.shaped('minecraft:anvil', [
    'III',
    ' i ',
    'iii',
  ], {
    I: 'minecraft:iron_ingot',
    i: 'minecraft:iron_nugget',
  }).id('minecraft:anvil')
  event.shaped('3x minecraft:bookshelf', [
    '###',
    'XXX',
    '###',
  ], {
    '#': '#minecraft:planks',
    X: 'minecraft:book',
  }).merge({ category: 'building' }).id('minecraft:bookshelf')
  event.shaped('4x minecraft:bricks', [
    '##',
    '##',
  ], {
    '#': 'minecraft:brick',
  }).merge({ category: 'building' }).id('minecraft:bricks')
  event.shaped('3x minecraft:chiseled_bookshelf', [
    '###',
    'XXX',
    '###',
  ], {
    '#': '#minecraft:planks',
    X: '#minecraft:wooden_slabs',
  }).merge({ category: 'building' }).id('minecraft:chiseled_bookshelf')
  event.shaped('minecraft:lodestone', [
    'SSS',
    'S#S',
    'SSS',
  ], {
    '#': 'minecraft:iron_ingot',
    S: 'minecraft:chiseled_stone_bricks',
  }).id('minecraft:lodestone')
  event.shaped('4x minecraft:nether_bricks', [
    '##',
    '##',
  ], {
    '#': 'minecraft:nether_brick',
  }).merge({ category: 'building' }).id('minecraft:nether_bricks')
  event.blasting('minecraft:netherite_ingot', 'minecraft:ancient_debris').xp(2.0).cookingTime(200).id('minecraft:netherite_ingot')
  event.blasting('minecraft:netherite_ingot', 'minecraft:netherite_scrap').xp(2.0).cookingTime(200).id('minecraft:netherite_scrap_from_blasting')
  event.shaped('minecraft:oak_boat', [
    '# #',
    '###',
  ], {
    '#': '#minecraft:planks',
  }).group('boat').id('minecraft:oak_boat')
  event.shapeless('minecraft:oak_chest_boat', [
    'minecraft:chest',
    'minecraft:oak_boat',
  ]).group('chest_boat').id('minecraft:oak_chest_boat')
  event.shaped('12x minecraft:powered_rail', [
    'X X',
    'X#X',
    'XRX',
  ], {
    '#': 'minecraft:stick',
    R: 'minecraft:redstone',
    X: 'minecraft:gold_ingot',
  }).id('minecraft:powered_rail')
  event.shaped('4x minecraft:red_nether_bricks', [
    'NW',
    'WN',
  ], {
    N: 'minecraft:nether_brick',
    W: 'minecraft:nether_wart',
  }).merge({ category: 'building' }).id('minecraft:red_nether_bricks')

  // New recipes.
  event.shaped('minecraft:bell', [
    'HhH',
    'HIH',
    'HiH',
  ], {
    I: 'minecraft:gold_ingot',
    H: 'minecraft:stone',
    h: 'minecraft:stick',
    i: 'minecraft:gold_nugget',
  }).id('minecraft:bell')
  event.shapeless('6x minecraft:bone_meal', [
    'kubejs:antler',
  ]).group('bonemeal').id('minecraft:bone_meal_from_antler')
  event.shaped('kubejs:chain_mesh', [
    '##',
    '##',
  ], {
    '#': 'iron_nugget',
  }).merge({ category: 'building' }).id('minecraft:chain_mesh')
  event.shaped('minecraft:chainmail_boots', [
    'X X',
    'X X',
  ], {
    X: 'kubejs:chain_mesh',
  }).merge({ category: 'equipment' }).id('minecraft:chainmail/chainmail_boots')
  event.shaped('minecraft:chainmail_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'kubejs:chain_mesh',
  }).merge({ category: 'equipment' }).id('minecraft:chainmail/chainmail_chestplate')
  event.shaped('minecraft:chainmail_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'kubejs:chain_mesh',
  }).merge({ category: 'equipment' }).id('minecraft:chainmail/chainmail_helmet')
  event.shaped('minecraft:chainmail_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'kubejs:chain_mesh',
  }).merge({ category: 'equipment' }).id('minecraft:chainmail/chainmail_leggings')
  event.smelting('kubejs:cooked_frog_leg', 'kubejs:frog_leg').xp(0.35).cookingTime(200).merge({ category: 'food' }).id('minecraft:cooked_frog_leg')
  event.campfireCooking('kubejs:cooked_frog_leg', 'kubejs:frog_leg').xp(0.35).cookingTime(600).merge({ category: 'food' }).id('minecraft:cooked_frog_leg_from_campfire_cooking')
  event.smoking('kubejs:cooked_frog_leg', 'kubejs:frog_leg').xp(0.35).cookingTime(100).merge({ category: 'food' }).id('minecraft:cooked_frog_leg_from_smoking')
  event.shaped('minecraft:netherite_axe', [
    'XX',
    'X#',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_axe')
  event.shaped('minecraft:netherite_boots', [
    'X X',
    'X X',
  ], {
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_boots')
  event.shaped('minecraft:netherite_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_chestplate')
  event.shaped('minecraft:netherite_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_helmet')
  event.shaped('minecraft:netherite_hoe', [
    'XX',
    ' #',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_hoe')
  event.shaped('minecraft:netherite_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_leggings')
  event.shaped('minecraft:netherite_pickaxe', [
    'XXX',
    ' # ',
    ' # ',
  ], {
    '#': 'minecraft:stick',
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_pickaxe')
  event.shaped('minecraft:netherite_shovel', [
    'X',
    '#',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_shovel')
  event.shaped('minecraft:netherite_sword', [
    'X',
    'X',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('minecraft:tungsten/netherite_sword')
})
