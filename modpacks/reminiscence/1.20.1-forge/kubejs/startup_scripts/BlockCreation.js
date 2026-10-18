// Contributors: Halex, omo50
// Registers custom blocks and block families.

// Create individual blocks
function REMI_createBlock(event, id, name, hardness, resistance, sound, mapColor, tool, requiresTool) {
  if (typeof requiresTool === 'undefined') requiresTool = true;

  var b = event.create(id)
    .displayName(name)
    .hardness(hardness)
    .resistance(resistance)
    .soundType(sound)
    .mapColor(mapColor)
    .requiresTool(requiresTool);

  if (tool) b.tagBlock('minecraft:mineable/' + tool);
  return b;
}

// Create individual slabs
function REMI_createSlab(event, id, name, hardness, resistance, sound, mapColor, tool, requiresTool) {
  if (typeof requiresTool === 'undefined') requiresTool = true;

  var b = event.create(id, 'slab')
    .displayName(name)
    .hardness(hardness)
    .resistance(resistance)
    .soundType(sound)
    .mapColor(mapColor)
    .requiresTool(requiresTool);

  if (tool) b.tagBlock('minecraft:mineable/' + tool);
  return b;
}

// Create entire families of blocks, including stairs, walls, and slabs
function REMI_createBlockFamily(event, baseId, baseName, hardness, resistance, sound, mapColor, tool, requiresTool) {
  if (typeof requiresTool === 'undefined') requiresTool = true;

  // Base block
  REMI_createBlock(event, baseId, baseName, hardness, resistance, sound, mapColor, tool, requiresTool);

  // Fix plural forms for variants
  function variantName(baseName, suffix) {
    if (baseName.endsWith("Bricks")) {
      return baseName.slice(0, -1) + " " + suffix; // "Bricks" -> "Brick"
    }
    if (baseName.endsWith("Tiles")) {
      return baseName.slice(0, -1) + " " + suffix; // "Tiles" -> "Tile"
    }
    return baseName + " " + suffix; // default
  }

  // Variants
  event.create(baseId + '_slab', 'slab')
    .displayName(variantName(baseName, 'Slab'))
    .hardness(hardness)
    .resistance(resistance)
    .soundType(sound)
    .mapColor(mapColor)
    .requiresTool(requiresTool)
    .tagBlock('minecraft:mineable/' + tool);

  event.create(baseId + '_stairs', 'stairs')
    .displayName(variantName(baseName, 'Stairs'))
    .hardness(hardness)
    .resistance(resistance)
    .soundType(sound)
    .mapColor(mapColor)
    .requiresTool(requiresTool)
    .tagBlock('minecraft:mineable/' + tool);

  event.create(baseId + '_wall', 'wall')
    .displayName(variantName(baseName, 'Wall'))
    .hardness(hardness)
    .resistance(resistance)
    .soundType(sound)
    .mapColor(mapColor)
    .requiresTool(requiresTool)
    .tagBlock('minecraft:mineable/' + tool);
}

// Putting the helpers to use
StartupEvents.registry("block", event => {
  
  // Simple single blocks
  REMI_createBlock(event, 'planked_stone', 'Planked Stone', 2, 5.0, 'stone', 'stone', 'pickaxe', false)
  REMI_createBlock(event, 'glowcelium', 'Glowcelium', 0.5, 0.5, 'gravel', 'gravel', 'shovel', false).lightLevel(0.4)
  REMI_createBlock(event, 'nether_wart_block', 'Nether Wart Block', 1, 1, 'stone', 'stone', 'hoe', false)

  REMI_createBlock(event, 'nullstone', 'Nullstone', 3, 9, 'stone', 'stone', 'pickaxe', true)
  REMI_createBlock(event, 'abyss_stone', 'Abyss Stone', 3, 9, 'stone', 'stone', 'pickaxe', true)
  REMI_createBlock(event, 'outer_rock', 'Outer Rock', 3, 9, 'stone', 'stone', 'pickaxe', true)
  REMI_createBlock(event, 'astral_rock', 'Astral Rock', 3, 9, 'stone', 'stone', 'pickaxe', true)

  REMI_createBlock(event, 'red_large_petal', 'Red Large Petal', 0.5, 0.5, 'grass', 'grass', 'hoe', false)
  REMI_createBlock(event, 'yellow_large_petal', 'Yellow Large Petal', 0.5, 0.5, 'grass', 'grass', 'hoe', false)

  // Block families
  REMI_createBlockFamily(event, 'fieldstone', 'Fieldstone', 3, 24.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'fired_fieldstone', 'Fired Fieldstone', 3, 24.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'fieldstone_bricks', 'Fieldstone Bricks', 3, 24.0, 'stone', 'stone', 'pickaxe')

  REMI_createBlockFamily(event, 'fired_cobblestone', 'Fired Cobblestone', 3, 12.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'mossy_fired_cobblestone', 'Mossy Fired Cobblestone', 3, 12.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'fired_bricks', 'Fired Bricks', 3, 12.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'enchanted_bricks', 'Enchanted Bricks', 3, 20.0, 'stone', 'stone', 'pickaxe')
  
  REMI_createBlockFamily(event, 'fired_cobbled_deepslate', 'Fired Cobbled Deepslate', 3.5, 6.0, 'deepslate', 'deepslate', 'pickaxe')
  REMI_createBlockFamily(event, 'mossy_fired_cobbled_deepslate', 'Mossy Fired Cobbled Deepslate', 3.5, 6.0, 'deepslate', 'deepslate', 'pickaxe')
  REMI_createBlockFamily(event, 'mossy_cobbled_deepslate', 'Mossy Cobbled Deepslate', 3.5, 6.0, 'deepslate', 'deepslate', 'pickaxe')
  REMI_createBlockFamily(event, 'mossy_cobbled_deepslate_bricks', 'Mossy Cobbled Deepslate Bricks', 3.5, 6.0, 'deepslate', 'deepslate', 'pickaxe')

  REMI_createBlockFamily(event, 'clorite_bricks', 'Azurite Bricks', 3, 12.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'chiseled_clorite', 'Chiseled Azurite', 3, 12.0, 'stone', 'stone', 'pickaxe')
  // REMI_createBlock(event, 'aseterite_pillar', 'Aseterite Pillar', 3, 12.0, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'chiseled_aseterite', 'Chiseled Aseterite', 3, 12.0, 'stone', 'stone', 'pickaxe')

  REMI_createBlockFamily(event, 'hardened_clay', 'Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'red_hardened_clay', 'Red Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'orange_hardened_clay', 'Orange Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'yellow_hardened_clay', 'Yellow Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'lime_hardened_clay', 'Lime Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'blue_hardened_clay', 'Blue Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'purple_hardened_clay', 'Purple Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'pink_hardened_clay', 'Pink Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'green_hardened_clay', 'Green Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'white_hardened_clay', 'White Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'black_hardened_clay', 'Black Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'brown_hardened_clay', 'Brown Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'light_blue_hardened_clay', 'Light Blue Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'cyan_hardened_clay', 'Cyan Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'magenta_hardened_clay', 'Magenta Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'light_gray_hardened_clay', 'Light Gray Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')
  REMI_createBlockFamily(event, 'gray_hardened_clay', 'Gray Hardened Clay', 1.25, 4.2, 'stone', 'stone', 'pickaxe')

  // Dawg I couldn't be fucked trying to assimilate this with the helper functions
  // CREDIT GOES TO HALEX
    event.create("aseterite_pillar")
      .hardness(3)
      .resistance(12.0)
      .soundType('stone')
      .mapColor('stone')
      .property(BlockProperties.AXIS)
      .placementState(event => event.set(BlockProperties.AXIS, event.clickedFace.axis))
      .model('kubejs:block/aseterite_pillar')
      .displayName("Aseterite Pillar")
      .requiresTool(true)
      .tagBlock("mineable/pickaxe")
      .blockstateJson = {
          "variants": {
              "axis=x": {
                  "model": "kubejs:block/aseterite_pillar",
                  "x": 90,
                  "y": 90
              },
              "axis=y": {
                  "model": "kubejs:block/aseterite_pillar"
              },
              "axis=z": {
                  "model": "kubejs:block/aseterite_pillar",
                  "x": 90
              }
          }
      }

    event.create("compressed_mass")
      .hardness(3)
      .resistance(12.0)
      .soundType('stone')
      .mapColor('stone')
      .property(BlockProperties.AXIS)
      .placementState(event => event.set(BlockProperties.AXIS, event.clickedFace.axis))
      .model('kubejs:block/compressed_mass')
      .displayName("Compressed Mass")
      .requiresTool(true)
      .tagBlock("mineable/pickaxe")
      .blockstateJson = {
          "variants": {
              "axis=x": {
                  "model": "kubejs:block/compressed_mass",
                  "x": 90,
                  "y": 90
              },
              "axis=y": {
                  "model": "kubejs:block/compressed_mass"
              },
              "axis=z": {
                  "model": "kubejs:block/compressed_mass",
                  "x": 90
              }
          }
      }

    event.create("large_flower_stem")
      .hardness(0.6)
      .resistance(0.6)
      .soundType('grass')
      .mapColor('grass')
      .property(BlockProperties.AXIS)
      .placementState(event => event.set(BlockProperties.AXIS, event.clickedFace.axis))
      .model('kubejs:block/large_flower_stem')
      .displayName("Large Flower Stem")
      .requiresTool(false)
      .tagBlock("mineable/hoe")
      .blockstateJson = {
          "variants": {
              "axis=x": {
                  "model": "kubejs:block/large_flower_stem",
                  "x": 90,
                  "y": 90
              },
              "axis=y": {
                  "model": "kubejs:block/large_flower_stem"
              },
              "axis=z": {
                  "model": "kubejs:block/large_flower_stem",
                  "x": 90
              }
          }
      }

  // Cobble families
  let cobbles = [
    ['cobbled_granite', 'Cobbled Granite'],
    ['cobbled_diorite', 'Cobbled Diorite'],
    ['cobbled_andesite', 'Cobbled Andesite'],

    ['mossy_cobbled_granite', 'Mossy Cobbled Granite'],
    ['mossy_cobbled_diorite', 'Mossy Cobbled Diorite'],
    ['mossy_cobbled_andesite', 'Mossy Cobbled Andesite'],

    ['mossy_fired_cobbled_granite', 'Mossy Fired Cobbled Granite'],
    ['mossy_fired_cobbled_diorite', 'Mossy Fired Cobbled Diorite'],
    ['mossy_fired_cobbled_andesite', 'Mossy Fired Cobbled Andesite'],

    ['cobbled_granite_bricks', 'Cobbled Granite Bricks'],
    ['cobbled_diorite_bricks', 'Cobbled Diorite Bricks'],
    ['cobbled_andesite_bricks', 'Cobbled Andesite Bricks'],

    ['mossy_cobbled_granite_bricks', 'Mossy Cobbled Granite Bricks'],
    ['mossy_cobbled_diorite_bricks', 'Mossy Cobbled Diorite Bricks'],
    ['mossy_cobbled_andesite_bricks', 'Mossy Cobbled Andesite Bricks'],

    ['fired_cobbled_granite', 'Fired Cobbled Granite'],
    ['fired_cobbled_diorite', 'Fired Cobbled Diorite'],
    ['fired_cobbled_andesite', 'Fired Cobbled Andesite'],
  ]
  cobbles.forEach(([id, name]) => {
    REMI_createBlockFamily(event, id, name, 2, 6.0, 'stone', 'stone', 'pickaxe')
  })

  // Ores
  REMI_createBlock(event, 'opal_ore', 'Opal Ore', 30, 1200, 'stone', 'stone', 'pickaxe')
    .tagBlock('minecraft:needs_diamond_tool').tagBlock('c:ores')
  REMI_createBlock(event, 'titanium_ore', 'Titanium Ore', 30, 1200, 'stone', 'stone', 'pickaxe')
    .tagBlock('minecraft:needs_diamond_tool').tagBlock('c:ores')
  REMI_createBlock(event, 'aquamarine_ore', 'Aquamarine Ore', 3, 3, 'stone', 'stone', 'shovel')
    .tagBlock('minecraft:needs_diamond_tool').tagBlock('c:ores')
  REMI_createBlock(event, 'onyx_ore', 'Onyx Ore', 4.5, 3, 'deepslate', 'deepslate', 'pickaxe')
    .tagBlock('minecraft:needs_diamond_tool').tagBlock('c:ores')
  REMI_createBlock(event, 'mantle', 'Mantle', 50, 3600000, 'deepslate', 'deepslate', 'pickaxe')
    .tagBlock('minecraft:needs_diamond_tool')

  // Smooth stone variants
  REMI_createBlock(event, 'smooth_granite', 'Smooth Granite', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'smooth_diorite', 'Smooth Diorite', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'smooth_andesite', 'Smooth Andesite', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'smooth_deepslate', 'Smooth Deepslate', 3, 6, 'stone', 'stone', 'pickaxe')

  REMI_createSlab(event, 'smooth_granite_slab', 'Smooth Granite Slab', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createSlab(event, 'smooth_diorite_slab', 'Smooth Diorite Slab', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createSlab(event, 'smooth_andesite_slab', 'Smooth Andesite Slab', 1.5, 6, 'stone', 'stone', 'pickaxe')
  REMI_createSlab(event, 'smooth_deepslate_slab', 'Smooth Deepslate Slab', 3, 6, 'stone', 'stone', 'pickaxe')

  // Sturdy stone variants
  REMI_createBlock(event, 'sturdy_granite', 'Sturdy Granite', 4, 10, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'sturdy_diorite', 'Sturdy Diorite', 4, 10, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'sturdy_andesite', 'Sturdy Andesite', 4, 10, 'stone', 'stone', 'pickaxe')
  REMI_createBlock(event, 'sturdy_deepslate', 'Sturdy Deepslate', 6, 10, 'stone', 'stone', 'pickaxe')

  // Crates (loop)
  let fruits = ['cherry','chestnut','cranberry','durian','mango','pear','plum','dragonfruit']
  fruits.forEach(fruit => {
    REMI_createBlock(event, `${fruit}_crate`, `${fruit.charAt(0).toUpperCase() + fruit.slice(1)} Crate`, 2.5, 2.5, 'wood', 'wood', 'axe', false)
  })
})