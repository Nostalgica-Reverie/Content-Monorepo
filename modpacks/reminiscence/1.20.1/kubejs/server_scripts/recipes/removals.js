// priority: 860
// Contributors: omo50
// One-off recipe removals that run after recipes/additions.js.

ServerEvents.recipes(event => {
  event.remove({ output: 'hookshot:hookshot' })

  // Per-item output removals for every unobtainable item. Redundant with the array filter in
  // recipes/unobtainable.js as long as every id in it resolves; kept until that is confirmed in-game.
  REMI_UNOBTAINABLE.forEach(item => event.remove({ output: item }))

  // These recipes would not go away with datapacks
  event.remove({ output: 'minecraft:nether_wart_block' })
  event.remove({ output: 'minecraft:stonecutter' })
  event.remove({ output: 'supplementaries:safe' })
  event.remove({ output: 'blockswapper:copper_block_swapper' })
  event.remove({ output: 'blockswapper:netherite_block_swapper' })

  const fletchingArrows = [
    'arrow',
    'awkward_tipped_arrow',
    'empty_tipped_arrow',
    'fire_resistance_tipped_arrow',
    'harming_tipped_arrow',
    'healing_tipped_arrow',
    'invisibility_tipped_arrow',
    'leaping_tipped_arrow',
    'luck_tipped_arrow',
    'mundane_tipped_arrow',
    'night_vision_tipped_arrow',
    'poison_tipped_arrow',
    'regeneration_tipped_arrow',
    'slow_falling_tipped_arrow',
    'slowness_tipped_arrow',
    'strength_tipped_arrow',
    'swiftness_tipped_arrow',
    'thick_tipped_arrow',
    'turtle_master_tipped_arrow',
    'water_breathing_tipped_arrow',
    'water_tipped_arrow',
    'weakness_tipped_arrow',

    'long_fire_resistance_tipped_arrow',
    'long_harming_tipped_arrow',
    'long_healing_tipped_arrow',
    'long_invisibility_tipped_arrow',
    'long_leaping_tipped_arrow',
    'long_luck_tipped_arrow',
    'long_mundane_tipped_arrow',
    'long_night_vision_tipped_arrow',
    'long_poison_tipped_arrow',
    'long_regeneration_tipped_arrow',
    'long_slow_falling_tipped_arrow',
    'long_slowness_tipped_arrow',
    'long_strength_tipped_arrow',
    'long_swiftness_tipped_arrow',
    'long_thick_tipped_arrow',
    'long_turtle_master_tipped_arrow',
    'long_water_breathing_tipped_arrow',
    'long_water_tipped_arrow',
    'long_weakness_tipped_arrow',

    'strong_harming_tipped_arrow',
    'strong_healing_tipped_arrow',
    'strong_invisibility_tipped_arrow',
    'strong_leaping_tipped_arrow',
    'strong_luck_tipped_arrow',
    'strong_mundane_tipped_arrow',
    'strong_night_vision_tipped_arrow',
    'strong_poison_tipped_arrow',
    'strong_regeneration_tipped_arrow',
    'strong_slow_falling_tipped_arrow',
    'strong_slowness_tipped_arrow',
    'strong_strength_tipped_arrow',
    'strong_swiftness_tipped_arrow',
    'strong_thick_tipped_arrow',
    'strong_turtle_master_tipped_arrow',
    'strong_water_breathing_tipped_arrow',
    'strong_water_tipped_arrow',
    'strong_weakness_tipped_arrow',
  ]
  fletchingArrows.forEach(arrow => event.remove({ id: `fletchingrecipe:fletching/${arrow}` }))
})
