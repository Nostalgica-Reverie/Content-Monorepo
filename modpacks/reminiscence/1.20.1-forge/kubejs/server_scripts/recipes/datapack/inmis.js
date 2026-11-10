// priority: 870
// Contributors: omo50
// Inmis recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('inmis:blazing_backpack', [
    '#f#',
    'fXf',
    '#f#',
  ], {
    '#': 'minecraft:netherite_ingot',
    f: 'minecraft:quartz',
    X: 'inmis:bejeweled_backpack',
  }).id('inmis:blazing_backpack')
  event.shaped('inmis:endless_backpack', [
    'beb',
    'eXe',
    'beb',
  ], {
    e: 'betterend:terminite_ingot',
    b: 'betterend:aeternium_ingot',
    X: 'inmis:withered_backpack',
  }).id('inmis:endless_backpack')
  event.shaped('inmis:gilded_backpack', [
    '#Y#',
    'YXY',
    '#Y#',
  ], {
    '#': 'minecraft:gold_ingot',
    X: 'inmis:plated_backpack',
    Y: 'minecraft:lapis_lazuli',
  }).id('inmis:gilded_backpack')
  event.shaped('inmis:plated_backpack', [
    '#Y#',
    'YXY',
    '#Y#',
  ], {
    '#': 'minecraft:iron_ingot',
    X: 'inmis:frayed_backpack',
    Y: 'minecraft:copper_ingot',
  }).id('inmis:plated_backpack')
  event.shaped('inmis:withered_backpack', [
    '#f#',
    'fXf',
    '#f#',
  ], {
    '#': 'aether:zanite_gemstone',
    f: 'kubejs:meteorite_ingot',
    X: 'inmis:blazing_backpack',
  }).id('inmis:withered_backpack')
})
