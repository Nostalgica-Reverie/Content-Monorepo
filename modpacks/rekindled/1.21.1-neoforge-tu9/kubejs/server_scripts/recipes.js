const STATIONS = ['blasting', 'smoking', 'campfire_cooking', 'stonecutting', 'smithing_transform', 'smithing_trim']

const LATER = [
  'mossy_stone_bricks_from_vine', 'mossy_stone_bricks_from_moss_block', 'cracked_stone_bricks',
  'mossy_cobblestone_from_vine', 'mossy_cobblestone_from_moss_block', 'stick_from_bamboo_item',
  'dried_kelp', 'honey_bottle', 'enchanted_golden_apple',
  'snow', 'sponge', 'gold_nugget_from_smelting'
]

// Ores only smelted into these from 1.0
const ORES = ['coal_from_smelting_coal_ore', 'redstone_from_smelting_redstone_ore', 'lapis_lazuli_from_smelting_lapis_ore']

ServerEvents.recipes(event => {
  const tu = global.TU

  STATIONS.forEach(type => event.remove({ type: `minecraft:${type}` }))
  LATER.forEach(id => event.remove({ id: `minecraft:${id}` }))
  event.remove({ id: 'legacy:string' })
  if (tu < 7) ORES.forEach(id => event.remove({ id: `minecraft:${id}` }))
  if (tu < 6) ['pumpkin_seeds', 'golden_apple'].forEach(id => event.remove({ id: `minecraft:${id}` }))
  else event.shapeless('4x minecraft:pumpkin_seeds', ['minecraft:carved_pumpkin']).id('minecraft:pumpkin_seeds')

  event.forEachRecipe({}, recipe => {
    let id = String(recipe.getId())
    let type = String(recipe.getType())
    if (type.includes('crafting_special')) {
      if (tu < 7 || !type.endsWith('repairitem')) event.remove({ id: id })
    } else if (!global.hasItem(recipe.getOriginalRecipeResult().id)) {
      event.remove({ id: id })
    }
  })

  const gold = tu < 7 ? 'minecraft:gold_ingot' : 'minecraft:gold_nugget'
  if (tu >= 6) event.shaped('minecraft:golden_apple', ['###', '#A#', '###'], { '#': gold, A: 'minecraft:apple' }).id('minecraft:golden_apple')

  if (tu < 5) event.shaped('minecraft:mushroom_stew', ['R', 'B', 'O'], { R: 'minecraft:red_mushroom', B: 'minecraft:brown_mushroom', O: 'minecraft:bowl' }).id('minecraft:mushroom_stew')

  if (tu < 9) event.shapeless('minecraft:stone_button', ['minecraft:stone', 'minecraft:stone']).id('minecraft:stone_button')

  event.shaped('minecraft:iron_door', ['##', '##', '##'], { '#': 'minecraft:iron_ingot' }).id('minecraft:iron_door')

  event.shaped(`${tu < 9 ? 1 : 3}x minecraft:oak_sign`, ['###', '###', ' / '], { '#': '#minecraft:planks', '/': 'minecraft:stick' }).id('minecraft:oak_sign')

  const slabs = {
    stone_slab: ['smooth_stone_slab', 'stone', 1],
    cobblestone_slab: ['cobblestone_slab', 'cobblestone', 1],
    sandstone_slab: ['sandstone_slab', 'sandstone', 1],
    oak_slab: [tu < 9 ? 'petrified_oak_slab' : 'oak_slab', 'oak_planks', 1],
    brick_slab: ['brick_slab', 'bricks', 5],
    stone_brick_slab: ['stone_brick_slab', 'stone_bricks', 5]
  }
  Object.keys(slabs).forEach(id => {
    let slab = slabs[id]
    if (tu >= slab[2]) event.shaped(`${tu < 9 ? 3 : 6}x minecraft:${slab[0]}`, ['###'], { '#': `minecraft:${slab[1]}` }).id(`minecraft:${id}`)
  })

  // Legacy4J's crafting table crashes when no banner recipe exists. Bedrock keeps this one out of reach.
  event.shaped('minecraft:white_banner', ['###', '###', '###'], { '#': 'minecraft:bedrock' }).id('rekindled:unused_banner')
  event.remove({ id: 'minecraft:decorated_pot' })

  if (tu >= 7) {
    event.shapeless('minecraft:glistering_melon_slice', ['minecraft:melon_slice', 'minecraft:gold_nugget']).id('minecraft:glistering_melon_slice')
    event.shaped('6x minecraft:nether_brick_fence', ['###', '###'], { '#': 'minecraft:nether_bricks' }).id('minecraft:nether_brick_fence')
  }
})
