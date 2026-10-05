// priority: 680
// Contributors: omo50
// Armor trim tags.

ServerEvents.tags('item', event => {
  // NOTE: kept as multi-argument add() calls, exactly as originally written.
  event.get('minecraft:trimmable_armor')
    .add('betterend:thallasium_helmet', 'betterend:terminite_helmet', 'betterend:aeternium_helmet')
    .add('betterend:thallasium_chestplate', 'betterend:terminite_chestplate', 'betterend:aeternium_chestplate')
    .add('betterend:thallasium_leggings', 'betterend:terminite_leggings', 'betterend:aeternium_leggings')
    .add('betterend:thallasium_boots', 'betterend:terminite_boots', 'betterend:aeternium_boots')

  event.add('minecraft:trim_materials', [
    'betterend:terminite_ingot',
    'betterend:thallasium_ingot',
    'kubejs:meteorite_ingot',
  ])
  event.remove('minecraft:trim_materials', [
    'aether:enchanted_gravitite',
    'deep_aether:skyjade',
    'deep_aether:stratus_ingot',
    'caverns_and_chasms:necromium_ingot',
    'caverns_and_chasms:living_flesh',
    'caverns_and_chasms:spinel',
  ])
})
