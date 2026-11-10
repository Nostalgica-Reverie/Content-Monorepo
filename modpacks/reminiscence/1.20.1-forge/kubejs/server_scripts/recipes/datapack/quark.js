// priority: 866
// Contributors: omo50
// Quark recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  const crystalLamps = [
    ['black', 'minecraft:black_dye'],
    ['blue', 'minecraft:cyan_dye'],
    ['green', 'minecraft:lime_dye'],
    ['indigo', 'minecraft:blue_dye'],
    ['orange', 'minecraft:orange_dye'],
    ['red', 'minecraft:red_dye'],
    ['violet', 'minecraft:pink_dye'],
    ['white', 'minecraft:white_dye'],
    ['yellow', 'minecraft:yellow_dye'],
  ]
  crystalLamps.forEach(([color, dye]) => {
    event.shaped(`quark:${color}_crystal_lamp`, [
      ' D ',
      'DAD',
      ' D ',
    ], {
      D: dye,
      A: 'minecraft:redstone_lamp',
    }).id(`quark:building/crafting/lamps/${color}_crystal_lamp`)
  })
  event.shaped('4x quark:midori_block', [
    '###',
    '###',
    '###',
  ], {
    '#': 'immersive_weathering:moss_clump',
  }).id('quark:building/crafting/midori_block')
  event.shaped('quark:pickarang', [
    'DWD',
    '  W',
    '  D',
  ], {
    W: '#minecraft:planks',
    D: 'kubejs:meteorite_ingot',
  }).id('quark:tools/crafting/pickarang_no_heart')
  event.shaped('minecraft:oak_chest_boat', [
    '#X#',
    '###',
  ], {
    '#': '#minecraft:planks',
    X: '#forge:chests/wooden',
  }).group('direct_chest_boat').id('quark:tweaks/crafting/utility/chest_boat/direct_oak_chest_boat')
})
