// priority: 879
// Contributors: omo50
// Recipes the "Remi Recipe Changes" datapack disabled that no other script removes.

ServerEvents.recipes(event => {
  const removed = [
    'aether:gravitite_jukebox',
    'aether:holystone_axe_repairing',
    'aether:holystone_hoe_repairing',
    'aether:holystone_pickaxe_repairing',
    'aether:holystone_shovel_repairing',
    'aether:holystone_sword_repairing',
    'aether:skyroot_axe_repairing',
    'aether:skyroot_bed',
    'aether:skyroot_hoe_repairing',
    'aether:skyroot_pickaxe_repairing',
    'aether:skyroot_shovel_repairing',
    'aether:skyroot_sword_repairing',
    'deep_aether:golden_berries_freezing',
    'immersive_weathering:acacia_log_unstrip',
    'immersive_weathering:acacia_wood_unstrip',
    'immersive_weathering:azalea_flower_pile',
    'immersive_weathering:bamboo_block_unstrip',
    'immersive_weathering:birch_log_unstrip',
    'immersive_weathering:birch_wood_unstrip',
    'immersive_weathering:cherry_log_unstrip',
    'immersive_weathering:crimson_hyphae_unstrip',
    'immersive_weathering:crimson_stem_unstrip',
    'immersive_weathering:dark_oak_log_unstrip',
    'immersive_weathering:dark_oak_wood_unstrip',
    'immersive_weathering:flower_crown',
    'immersive_weathering:ice_sickle',
    'immersive_weathering:jungle_log_unstrip',
    'immersive_weathering:jungle_wood_unstrip',
    'immersive_weathering:oak_log_unstrip',
    'immersive_weathering:oak_wood_unstrip',
    'immersive_weathering:spruce_log_unstrip',
    'immersive_weathering:spruce_wood_unstrip',
    'immersive_weathering:warped_hyphae_unstrip',
    'immersive_weathering:warped_stem_unstrip',
    'minecraft:netherite_scrap',
    'minecraft:repair_item',
    'upgrade_aquatic:music_disc_atlantis',
  ]
  removed.forEach(id => event.remove({ id: id }))
})
