// priority: 850
// Contributors: Cobyte, omo50
// Re-dye any Quark stool.

ServerEvents.recipes(event => {
  const colors = [
    'white', 'light_gray', 'gray', 'black', 'brown', 'red', 'orange', 'yellow',
    'lime', 'green', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink',
  ]

  colors.forEach(color => {
    event.shapeless(Item.of(`quark:${color}_stool`, 1), ['#quark:stools', `#forge:dyes/${color}`])
  })
})
