// priority: 780
// Contributors: omo50
// Ore item tags.

ServerEvents.tags('item', event => {
  const ores = ['kubejs:aquamarine_ore', 'kubejs:opal_ore', 'kubejs:titanium_ore', 'deep_aether:skyjade_ore']

  event.add('c:ores', ores)
  event.add('forge:ores', ores)
})
