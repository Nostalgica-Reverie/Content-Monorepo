// priority: 877
// Contributors: omo50
// BetterEnd recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('betterend:respawn_obelisk', [
    'CSC',
    'CSC',
    'AAA',
  ], {
    A: 'betterend:thallasium_block',
    C: 'betterend:crystal_shards',
    S: 'minecraft:phantom_membrane',
  }).id('betterend:respawn_obelisk')
  event.shaped('betterend:terminite_axe', [
    'XX',
    'X#',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:terminite_ingot',
  }).merge({ category: 'equipment' }).id('betterend:terminite_axe')
  event.shaped('betterend:terminite_boots', [
    '# #',
    '# #',
  ], {
    '#': 'betterend:terminite_ingot',
  }).group('end_metal_boots').id('betterend:terminite_boots')
  event.shaped('betterend:terminite_chestplate', [
    '# #',
    '###',
    '###',
  ], {
    '#': 'betterend:terminite_ingot',
  }).group('end_metal_chestplates').id('betterend:terminite_chestplate')
  event.shaped('betterend:terminite_helmet', [
    '###',
    '# #',
  ], {
    '#': 'betterend:terminite_ingot',
  }).group('end_metal_helmets').id('betterend:terminite_helmet')
  event.shaped('betterend:terminite_hoe', [
    'XX',
    ' #',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:terminite_ingot',
  }).merge({ category: 'equipment' }).id('betterend:terminite_hoe')
  event.shapeless('minecraft:barrier', ['minecraft:air']).id('betterend:terminite_ingot_from_nuggets')
  event.shaped('betterend:terminite_leggings', [
    '###',
    '# #',
    '# #',
  ], {
    '#': 'betterend:terminite_ingot',
  }).group('end_metal_leggings').id('betterend:terminite_leggings')
  event.shaped('betterend:terminite_pickaxe', [
    'XXX',
    ' # ',
    ' # ',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:terminite_ingot',
  }).merge({ category: 'equipment' }).id('betterend:terminite_pickaxe')
  event.shaped('betterend:terminite_shovel', [
    'X',
    '#',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:terminite_ingot',
  }).merge({ category: 'equipment' }).id('betterend:terminite_shovel')
  event.shaped('betterend:terminite_sword', [
    'X',
    'X',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:terminite_ingot',
  }).merge({ category: 'equipment' }).id('betterend:terminite_sword')

  // New recipes.
  event.shaped('betterend:thallasium_axe', [
    'XX',
    'X#',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_axe')
  event.shaped('betterend:thallasium_boots', [
    'X X',
    'X X',
  ], {
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_boots')
  event.shaped('betterend:thallasium_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_chestplate')
  event.shaped('betterend:thallasium_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_helmet')
  event.shaped('betterend:thallasium_hoe', [
    'XX',
    ' #',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_hoe')
  event.shaped('betterend:thallasium_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_leggings')
  event.shaped('betterend:thallasium_pickaxe', [
    'XXX',
    ' # ',
    ' # ',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_pickaxe')
  event.shaped('betterend:thallasium_shovel', [
    'X',
    '#',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_shovel')
  event.shaped('betterend:thallasium_sword', [
    'X',
    'X',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:thallasium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:bismuth/thallasium_sword')
  event.shaped('betterend:aeternium_axe', [
    'XX',
    'X#',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_axe')
  event.shaped('betterend:aeternium_boots', [
    'X X',
    'X X',
  ], {
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_boots')
  event.shaped('betterend:aeternium_chestplate', [
    'X X',
    'XXX',
    'XXX',
  ], {
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_chestplate')
  event.shaped('betterend:aeternium_helmet', [
    'XXX',
    'X X',
  ], {
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_helmet')
  event.shaped('betterend:aeternium_hoe', [
    'XX',
    ' #',
    ' #',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_hoe')
  event.shaped('betterend:aeternium_leggings', [
    'XXX',
    'X X',
    'X X',
  ], {
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_leggings')
  event.shaped('betterend:aeternium_pickaxe', [
    'XXX',
    ' # ',
    ' # ',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_pickaxe')
  event.shaped('betterend:aeternium_shovel', [
    'X',
    '#',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_shovel')
  event.shaped('betterend:aeternium_sword', [
    'X',
    'X',
    '#',
  ], {
    '#': 'minecraft:stick',
    X: 'betterend:aeternium_ingot',
  }).merge({ category: 'equipment' }).id('betterend:titanium/aeternium_sword')
  event.blasting('betterend:aeternium_ingot', 'kubejs:raw_titanium').xp(2.0).cookingTime(200).id('betterend:titanium/titanium_ingot')
})
