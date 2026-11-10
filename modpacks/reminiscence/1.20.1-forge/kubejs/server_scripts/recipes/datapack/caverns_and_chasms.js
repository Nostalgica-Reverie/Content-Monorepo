// priority: 875
// Contributors: omo50
// Caverns & Chasms recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('caverns_and_chasms:barometer', [
    ' # ',
    '#X#',
    ' # ',
  ], {
    '#': '#forge:ingots/silver',
    X: 'minecraft:redstone',
  }).merge({ category: 'equipment' }).id('caverns_and_chasms:barometer')
  event.shaped('2x caverns_and_chasms:bejeweled_pearl', [
    ' S ',
    'SPS',
    ' S ',
  ], {
    P: 'minecraft:ender_pearl',
    S: 'minecraft:lapis_lazuli',
  }).id('caverns_and_chasms:bejeweled_pearl')
  event.shapeless('4x caverns_and_chasms:blunt_arrow', [
    'minecraft:arrow',
    'minecraft:lapis_lazuli',
  ]).merge({ category: 'equipment' }).id('caverns_and_chasms:blunt_arrow')
  event.shaped('minecraft:bundle', [
    'S',
    'R',
  ], {
    R: 'minecraft:rabbit_hide',
    S: 'minecraft:string',
  }).merge({ category: 'equipment' }).id('caverns_and_chasms:bundle')
  event.shaped('2x caverns_and_chasms:exile_armor_trim_smithing_template', [
    'C#C',
    'CSC',
    'C#C',
  ], {
    '#': 'minecraft:emerald',
    C: 'minecraft:netherrack',
    S: 'caverns_and_chasms:exile_armor_trim_smithing_template',
  }).id('caverns_and_chasms:exile_armor_trim_smithing_template')
  event.shaped('caverns_and_chasms:golden_bucket', [
    '# #',
    ' # ',
  ], {
    '#': 'minecraft:gold_ingot',
  }).id('caverns_and_chasms:golden_bucket')
  event.shaped('4x caverns_and_chasms:lapis_bricks', [
    '##',
    '##',
  ], {
    '#': 'minecraft:lapis_block',
  }).merge({ category: 'building' }).id('caverns_and_chasms:lapis_bricks')
  event.shaped('4x caverns_and_chasms:tmt', [
    ' S ',
    'STS',
    ' S ',
  ], {
    S: 'minecraft:lapis_lazuli',
    T: 'minecraft:tnt',
  }).merge({ category: 'redstone' }).id('caverns_and_chasms:tmt')

  // New recipes.
  event.shaped('caverns_and_chasms:necromium_boots', [
    '# #',
    '# #',
  ], {
    '#': 'minecraft:bone',
  }).id('caverns_and_chasms:bone_boots')
  event.shaped('caverns_and_chasms:necromium_chestplate', [
    '# #',
    '###',
    '###',
  ], {
    '#': 'minecraft:bone',
  }).id('caverns_and_chasms:bone_chestplate')
  event.shaped('caverns_and_chasms:necromium_helmet', [
    '###',
    '# #',
  ], {
    '#': 'minecraft:bone',
  }).id('caverns_and_chasms:bone_helmet')
  event.shaped('caverns_and_chasms:necromium_leggings', [
    '###',
    '# #',
    '# #',
  ], {
    '#': 'minecraft:bone',
  }).id('caverns_and_chasms:bone_leggings')
})
