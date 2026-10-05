// priority: 710
// Contributors: omo50
// Aether / Deep Aether dungeon loot, skyroot stick, skyjade and gravitite tags.

ServerEvents.tags('item', event => {
  // Dungeon loot
  event.remove('aether:bronze_dungeon_loot', ['aether:cloud_staff', 'aether:lightning_knife'])
  event.add('aether:bronze_dungeon_loot', 'aether:swet_cape')

  event.remove('deep_aether:brass_dungeon_loot', [
    'deep_aether:aercloud_necklace',
    'aether:swet_cape',
    'deep_aether:wind_shield',
    'deep_aether:cloud_cape',
    'deep_aether:music_disc_cyclone',
  ])

  event.remove('aether:silver_dungeon_loot', 'aether:regeneration_stone')
  event.add('aether:silver_dungeon_loot', [
    'aether:lightning_knife',
    'aether:cloud_staff',
    'deep_aether:wind_shield',
    'deep_aether:music_disc_cyclone',
  ])

  event.remove('aether:gold_dungeon_loot', ['aether:vampire_blade', 'aether:pig_slayer'])
  event.add('aether:gold_dungeon_loot', 'deep_aether:cloud_cape')

  event.remove('deep_aether:flawless_items', [
    'deep_aether:floaty_scarf',
    'deep_aether:sun_core',
    'deep_aether:medal_of_honor',
    'deep_aether:slider_eye',
    'deep_aether:aerwhale_saddle',
  ])

  // Skyroot sticks are plain sticks
  event.remove('forge:rods', 'aether:skyroot_stick')
  event.remove('forge:rods/wooden', 'aether:skyroot_stick')
  event.remove('deep_aether:all_sticks', 'aether:skyroot_stick')
  event.add('aether:skyroot_stick', 'minecraft:stick')

  // Skyjade
  event.remove('deep_aether:skyjade_repairing', 'deep_aether:skyjade')
  event.add('deep_aether:skyjade_repairing', 'minecraft:emerald')
  event.remove('aether:treated_as_aether_item', ['deep_aether:skyjade', 'deep_aether:stratus_ingot'])

  // Meteorite ingots replace enchanted gravitite
  event.add('aether:processed/gravitite', 'kubejs:meteorite_ingot')
  event.remove('aether:processed/gravitite', 'aether:enchanted_gravitite')
  event.add('aether:gravitite_repairing', 'kubejs:meteorite_ingot')
  event.remove('aether:gravitite_repairing', 'aether:enchanted_gravitite')
  event.add('forge:storage_blocks', 'aether:enchanted_gravitite')
})
