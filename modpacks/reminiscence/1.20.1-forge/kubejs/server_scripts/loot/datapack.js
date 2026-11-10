// priority: 10
// Contributors: omo50

// Tables the datapack emptied, or broke so that they no longer loaded.
ServerEvents.genericLootTables(event => {
  const emptied = [
    'aether:chests/dungeon/gold/gold_dungeon_treasure',
    'betterend:chests/biome',
    'betterend:chests/chorus_forest',
    'betterend:chests/common',
    'betterend:chests/end_village_bonus_loot',
    'betterend:chests/end_village_loot',
    'betterend:chests/end_village_template_loot',
    'betterend:chests/foggy_mushroomland',
    'betterend:chests/lantern_woods',
    'betterend:chests/shadow_forest',
    'betterend:chests/umbrella_jungle',
    'deep_aether:chests/dungeon/brass/brass_dungeon_combinder_loot',
    'deep_aether:chests/dungeon/brass/brass_dungeon_combinder_loot_sub_1',
    'deep_aether:chests/dungeon/brass/brass_dungeon_combinder_loot_sub_2',
    'deep_aether:chests/dungeon/brass/brass_dungeon_combinder_loot_sub_3',
    'deep_aether:chests/dungeon/brass/brass_dungeon_fodder',
    'farmersdelight:chests/fd_bastion_treasure',
    'farmersdelight:chests/fd_ruined_portal',
    'naturalist:gameplay/fishing/fish',
    'quark:entities/wraith',
    'supplementaries:inject/mineshaft_rope',
  ]
  emptied.forEach(id => event.addJson(id, {}))

  // These eight match vanilla's own empty mob tables, which mods had filled in.
  const emptiedMobs = [
    'minecraft:entities/illusioner',
    'minecraft:entities/piglin',
    'minecraft:entities/piglin_brute',
    'minecraft:entities/pillager',
    'minecraft:entities/silverfish',
    'minecraft:entities/villager',
    'minecraft:entities/wandering_trader',
    'minecraft:entities/wither',
  ]
  emptiedMobs.forEach(id => event.addJson(id, { type: 'minecraft:entity', random_sequence: id }))
})

// Same tables, one item swapped. Count and functions carry over (preserveCount).
LootJS.modifiers(event => {
  const swaps = [
    ['aether:blocks/crystal_fruit_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['aether:blocks/crystal_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['aether:blocks/decorated_holiday_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['aether:blocks/golden_oak_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['aether:blocks/holiday_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['aether:blocks/skyroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['caverns_and_chasms:entities/mime', 'caverns_and_chasms:spinel', 'minecraft:lapis_lazuli'],
    ['deep_aether:blocks/aseterite', 'deep_aether:cobbled_aseterite', 'deep_aether:aseterite'],
    ['deep_aether:blocks/blue_roseroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/conberry_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/cruderoot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/flowering_blue_roseroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/flowering_roseroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/raw_clorite', 'deep_aether:raw_clorite', 'aether:holystone'],
    ['deep_aether:blocks/roseroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/skyjade_ore', 'deep_aether:skyjade', 'minecraft:emerald'],
    ['deep_aether:blocks/sunroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:blocks/yagroot_leaves', 'aether:skyroot_stick', 'minecraft:stick'],
    ['deep_aether:entities/quail', 'deep_aether:raw_quail', 'minecraft:chicken'],
    ['minecraft:blocks/ancient_debris', 'minecraft:ancient_debris', 'minecraft:netherite_scrap'],
    ['minecraft:entities/turtle', 'minecraft:seagrass', 'minecraft:scute'],
    ['minecraft:entities/zombie_villager', 'minecraft:emerald', 'minecraft:iron_ingot'],
    ['naturalist:entities/deer', 'naturalist:antler', 'kubejs:antler'],
    ['upgrade_aquatic:entities/great_thrasher', 'upgrade_aquatic:disc_fragment_atlantis', 'minecraft:prismarine_shard'],
  ]
  swaps.forEach(([table, from, to]) => event.addLootTableModifier(table).replaceLoot(from, to, true))

  // The datapack broke these Deep Aether loot modifiers on purpose, which turned them off.
  event.removeGlobalModifier(
    'deep_aether:gold_loot_modifiers',
    'deep_aether:gold_loot_stratus_upgrade',
    'deep_aether:silver_loot_modifiers',
    'deep_aether:silver_loot_reward_modifiers',
    'deep_aether:stormforged_upgrade_treasure'
  )
})
