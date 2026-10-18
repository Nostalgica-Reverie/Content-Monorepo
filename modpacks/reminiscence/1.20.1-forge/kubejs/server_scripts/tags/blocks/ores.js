// Contributors: omo50
// Ore block tags and tool tiers.

ServerEvents.tags('block', event => {
  event.add('bettercopper:incorrect_for_copper_tool', [
    'aether:gravitite_ore',
    'minecraft:diamond_ore',
    'minecraft:deepslate_diamond_ore',
  ])

  const ores = ['kubejs:aquamarine_ore', 'kubejs:opal_ore', 'kubejs:titanium_ore', 'deep_aether:skyjade_ore']
  event.add('c:ores', ores)
  event.add('forge:ores', ores)

  // Read by startup_scripts/TitaniumFix.js
  event.add('minecraft:needs_high_tier_tool', ['kubejs:titanium_ore', 'kubejs:opal_ore'])
})
