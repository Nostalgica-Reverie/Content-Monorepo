// priority: 90
// What each title update added, by minecraft.wiki's Xbox 360 Edition changelogs.
// Everything from Minecraft that isn't listed here is taken out of the game.

const ITEMS = {
  1: `
    apple arrow bedrock birch_leaves birch_log birch_sapling black_wool blue_wool bone bone_meal book
    bookshelf bow bowl bread brick bricks brown_mushroom brown_wool bucket cactus cake carved_pumpkin
    charcoal chest chest_minecart clay clay_ball clock coal coal_ore cobblestone cobblestone_slab
    cobblestone_stairs cocoa_beans cod compass cooked_cod cooked_porkchop cookie crafting_table cyan_dye
    cyan_wool dandelion dead_bush detector_rail diamond diamond_axe diamond_block diamond_boots
    diamond_chestplate diamond_helmet diamond_hoe diamond_leggings diamond_ore diamond_pickaxe
    diamond_shovel diamond_sword dirt dispenser egg feather fern fishing_rod flint flint_and_steel furnace
    furnace_minecart glass glowstone glowstone_dust gold_block gold_ingot gold_ore golden_apple golden_axe
    golden_boots golden_chestplate golden_helmet golden_hoe golden_leggings golden_pickaxe golden_shovel
    golden_sword grass_block gravel gray_dye gray_wool green_dye green_wool gunpowder ice ink_sac iron_axe
    iron_block iron_boots iron_chestplate iron_door iron_helmet iron_hoe iron_ingot iron_leggings iron_ore
    iron_pickaxe iron_shovel iron_sword jack_o_lantern jukebox ladder lapis_block lapis_lazuli lapis_ore
    lava_bucket leather leather_boots leather_chestplate leather_helmet leather_leggings lever
    light_blue_dye light_blue_wool light_gray_dye light_gray_wool lime_dye lime_wool magenta_dye
    magenta_wool map milk_bucket minecart mossy_cobblestone mushroom_stew music_disc_13 music_disc_cat
    netherrack note_block oak_boat oak_door oak_fence oak_leaves oak_log oak_planks oak_pressure_plate
    oak_sapling oak_sign oak_stairs oak_trapdoor obsidian orange_dye orange_wool painting paper
    petrified_oak_slab pink_dye pink_wool poppy porkchop powered_rail purple_dye purple_wool rail red_bed
    red_dye red_mushroom red_wool redstone redstone_ore redstone_torch repeater saddle sand sandstone
    sandstone_slab short_grass slime_ball smooth_stone_slab snow snow_block snowball soul_sand spawner
    sponge spruce_leaves spruce_log spruce_sapling stick stone stone_axe stone_button stone_hoe
    stone_pickaxe stone_pressure_plate stone_shovel stone_sword string sugar sugar_cane tnt torch
    water_bucket wheat wheat_seeds white_wool wooden_axe wooden_hoe wooden_pickaxe wooden_shovel
    wooden_sword yellow_dye yellow_wool
  `,
  3: `
    piston sticky_piston shears
  `,
  5: `
    chainmail_helmet chainmail_chestplate chainmail_leggings chainmail_boots stone_bricks mossy_stone_bricks
    cracked_stone_bricks infested_stone infested_cobblestone infested_stone_bricks brick_slab
    stone_brick_slab brick_stairs stone_brick_stairs brown_mushroom_block red_mushroom_block mushroom_stem
    melon vine iron_bars glass_pane oak_fence_gate chicken cooked_chicken beef cooked_beef ender_pearl
    melon_seeds melon_slice pumpkin_seeds rotten_flesh cobweb music_disc_11 music_disc_blocks
    music_disc_chirp music_disc_far music_disc_mall music_disc_mellohi music_disc_stal music_disc_strad
    music_disc_wait music_disc_ward
  `,
  7: `
    end_portal_frame end_stone nether_bricks nether_brick_fence nether_brick_stairs brewing_stand
    enchanting_table cauldron lily_pad mycelium blaze_rod ghast_tear gold_nugget glass_bottle potion
    splash_potion spider_eye fermented_spider_eye ender_eye glistering_melon_slice nether_wart blaze_powder
    magma_cream experience_bottle
  `,
  9: `
    spruce_planks birch_planks oak_slab spruce_slab birch_slab spruce_stairs birch_stairs sandstone_stairs
    nether_brick_slab oak_button dragon_egg fire_charge nether_brick item_frame blaze_spawn_egg
    cave_spider_spawn_egg chicken_spawn_egg ghast_spawn_egg magma_cube_spawn_egg mooshroom_spawn_egg
    pig_spawn_egg sheep_spawn_egg silverfish_spawn_egg skeleton_spawn_egg slime_spawn_egg spider_spawn_egg
    squid_spawn_egg villager_spawn_egg wolf_spawn_egg zombified_piglin_spawn_egg zombie_spawn_egg
    cow_spawn_egg creeper_spawn_egg enderman_spawn_egg
  `
}

const MOBS = {
  1: `
    chicken cow creeper ghast pig sheep skeleton slime spider squid wolf zombie zombified_piglin
  `,
  5: `
    cave_spider enderman silverfish
  `,
  7: `
    blaze magma_cube mooshroom snow_golem villager
  `,
  9: `
    ender_dragon
  `
}

function until(table) {
  let found = {}
  Object.keys(table).forEach(added => {
    if (Number(added) > global.TU) return
    table[added].trim().split(/\s+/).forEach(name => { found[name] = true })
  })
  return found
}

const items = until(ITEMS)
const mobs = until(MOBS)
items.air = items.filled_map = true

function inEra(table, id) {
  let parts = String(id).split(':')
  return parts[0] != 'minecraft' || table[parts[1]] === true
}

global.hasItem = id => inEra(items, id)
global.hasMob = id => inEra(mobs, id)
