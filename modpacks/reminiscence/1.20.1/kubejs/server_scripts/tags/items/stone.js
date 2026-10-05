// priority: 740
// Contributors: omo50
// Stone tool/crafting materials, cobblestone, and the andesite/diorite/granite groups.

ServerEvents.tags('item', event => {
  const stoneMaterials = [
    'aether:holystone',
    'kubejs:fired_cobblestone',
    'kubejs:cobbled_granite',
    'kubejs:cobbled_diorite',
    'kubejs:cobbled_andesite',
    'kubejs:fired_cobbled_granite',
    'kubejs:fired_cobbled_diorite',
    'kubejs:fired_cobbled_andesite',
  ]

  event.add('quark:stone_tool_materials', stoneMaterials.concat(['deep_aether:clorite', 'deep_aether:aseterite']))
  event.add('minecraft:stone_crafting_materials', stoneMaterials)

  event.add('forge:cobblestone', [
    'kubejs:fired_cobblestone',
    'kubejs:mossy_fired_cobblestone',
    'kubejs:mossy_cobbled_granite',
    'kubejs:cobbled_granite',
    'kubejs:fired_cobbled_granite',
    'kubejs:mossy_fired_cobbled_granite',
    'kubejs:mossy_cobbled_andesite',
    'kubejs:cobbled_andesite',
    'kubejs:fired_cobbled_andesite',
    'kubejs:cobbled_diorite',
    'kubejs:mossy_cobbled_diorite',
    'kubejs:fired_cobbled_diorite',
    'kubejs:mossy_fired_cobbled_diorite',
    'kubejs:mossy_fired_cobbled_andesite',
    'kubejs:fired_cobbled_deepslate',
    'kubejs:mossy_fired_cobbled_deepslate',
    'kubejs:mossy_cobbled_deepslate',
  ])

  event.add('minecraft:andesite', ['minecraft:andesite', 'kubejs:cobbled_andesite'])
  event.add('minecraft:diorite', ['minecraft:diorite', 'kubejs:cobbled_diorite'])
  event.add('minecraft:granite', ['minecraft:granite', 'kubejs:cobbled_granite'])
})
