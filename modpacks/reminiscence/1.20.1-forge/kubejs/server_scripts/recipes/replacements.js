// priority: 895
// Contributors: omo50
// Ingredient swaps, plus removal of any recipe using an item tagged #minecraft:goaway.
// Runs before recipes/unobtainable.js so swapped recipes survive the unobtainable-input removal.

ServerEvents.recipes(event => {
  event.replaceInput({ input: 'aether:skyroot_stick' }, 'aether:skyroot_stick', 'minecraft:stick')
  event.replaceInput({ input: 'caverns_and_chasms:spinel' }, 'caverns_and_chasms:spinel', 'minecraft:lapis_lazuli')

  event.remove({ input: '#minecraft:goaway' })
})
