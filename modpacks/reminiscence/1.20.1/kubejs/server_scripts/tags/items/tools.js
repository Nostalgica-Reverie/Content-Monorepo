// priority: 770
// Contributors: omo50
// Copper tool tags, Farmer's Delight knife cleanup, and pickaxes that can break mantle.

ServerEvents.tags('item', event => {
  const fdKnives = ['farmersdelight:diamond_knife', 'farmersdelight:golden_knife', 'farmersdelight:netherite_knife']
  const copperTools = [
    'bettercopper:copper_pickaxe',
    'bettercopper:copper_axe',
    'bettercopper:copper_shovel',
    'bettercopper:copper_sword',
    'bettercopper:copper_hoe',
  ]

  event.add('forge:tools/knives', 'kubejs:copper_knife')
  event.remove('forge:tools/knives', fdKnives)

  event.add('aether:slider_damaging_items', 'bettercopper:copper_pickaxe')

  event.add('forge:tools', copperTools)
  event.remove('forge:tools', fdKnives)

  event.add('minecraft:tools', copperTools)

  event.add('forge:tools/pickaxes', 'bettercopper:copper_pickaxe')
  event.add('forge:tools/axes', 'bettercopper:copper_axe')
  event.add('forge:tools/shovels', 'bettercopper:copper_shovel')
  event.add('forge:tools/hoes', 'bettercopper:copper_hoe')

  event.add('c:pickaxes', 'bettercopper:copper_pickaxe')
  event.add('c:axes', 'bettercopper:copper_axe')
  event.add('c:shovels', 'bettercopper:copper_shovel')
  event.add('c:hoes', 'bettercopper:copper_hoe')

  event.add('minecraft:pickaxes', 'bettercopper:copper_pickaxe')
  event.add('minecraft:axes', 'bettercopper:copper_axe')
  event.add('minecraft:shovels', 'bettercopper:copper_shovel')
  event.add('minecraft:hoes', 'bettercopper:copper_hoe')

  event.add('farmersdelight:straw_harvesters', 'kubejs:copper_knife')
  event.remove('farmersdelight:straw_harvesters', fdKnives)

  event.add('farmersdelight:tools/knives', 'kubejs:copper_knife')
  event.remove('farmersdelight:tools/knives', fdKnives)

  event.add('c:swords', 'bettercopper:copper_sword')
  event.add('minecraft:swords', 'bettercopper:copper_sword')

  event.add('minecraft:can_break_mantle', [
    'aether:valkyrie_pickaxe',
    'aether:gravitite_pickaxe',
    'betterend:terminite_pickaxe',
    'betterend:aeternium_pickaxe',
  ])
})
