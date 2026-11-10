// priority: 864
// Contributors: omo50
// Supplementaries recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  const candleColors = [
    'black',
    'blue',
    'brown',
    'cyan',
    'gray',
    'green',
    'light_blue',
    'light_gray',
    'lime',
    'magenta',
    'orange',
    'pink',
    'purple',
    'red',
    'white',
    'yellow',
  ]
  candleColors.forEach(color => {
    event.shaped(`supplementaries:candle_holder_${color}`, [
      'NCN',
      ' N ',
    ], {
      C: `minecraft:${color}_candle`,
      N: 'minecraft:iron_nugget',
    }).group('candle_holder').merge({ category: 'building' }).id(`supplementaries:candle_holders/candle_holder_${color}`)
  })
  event.shaped('4x supplementaries:ash_bricks', [
    '##',
    '##',
  ], {
    '#': 'supplementaries:ash_brick',
  }).id('supplementaries:ash_bricks')
  event.shaped('supplementaries:candle_holder', [
    'NCN',
    ' N ',
  ], {
    C: 'minecraft:candle',
    N: 'minecraft:iron_nugget',
  }).merge({ category: 'building' }).id('supplementaries:candle_holders/candle_holder')
  event.shaped('supplementaries:candle_holder_ender', [
    '1',
    '2',
  ], {
    1: 'buzzier_bees:cupric_candle',
    2: 'minecraft:iron_nugget',
  }).id('supplementaries:candle_holders/candle_holder_cupric')
  event.shaped('supplementaries:candle_holder_soul', [
    '1',
    '2',
  ], {
    1: 'buzzier_bees:soul_candle',
    2: 'minecraft:iron_nugget',
  }).id('supplementaries:candle_holders/candle_holder_soul')
  event.shaped('4x supplementaries:lapis_bricks', [
    '##',
    '##',
  ], {
    '#': 'minecraft:lapis_lazuli',
  }).id('supplementaries:lapis_bricks')
  event.shaped('supplementaries:lock_block', [
    '101',
    '020',
    '101',
  ], {
    1: 'caverns_and_chasms:silver_ingot',
    0: '#minecraft:planks',
    2: 'minecraft:redstone',
  }).id('supplementaries:lock_block')
  event.shaped('supplementaries:lunch_basket', [
    ' 0 ',
    '010',
    '222',
  ], {
    1: '#minecraft:wool_carpets',
    2: '#minecraft:nether_planks',
    0: 'minecraft:bamboo',
  }).id('supplementaries:lunch_basket')
  event.shaped('supplementaries:relayer', [
    '111',
    '##2',
    '111',
  ], {
    '#': 'minecraft:redstone',
    1: 'minecraft:cobblestone',
    2: 'caverns_and_chasms:silver_ingot',
  }).id('supplementaries:relayer')
  event.shaped('supplementaries:spring_launcher', [
    '010',
    '020',
    '030',
  ], {
    0: 'caverns_and_chasms:silver_ingot',
    1: 'minecraft:slime_block',
    2: 'minecraft:sticky_piston',
    3: 'minecraft:gunpowder',
  }).id('supplementaries:spring_launcher')

  // New recipes.
  event.shaped('supplementaries:globe', [
    'SS ',
    'SsG',
    ' B ',
  ], {
    s: 'minecraft:lapis_block',
    S: 'minecraft:gold_nugget',
    B: 'minecraft:gold_ingot',
    G: 'minecraft:green_dye',
  }).id('supplementaries:globe')
})
