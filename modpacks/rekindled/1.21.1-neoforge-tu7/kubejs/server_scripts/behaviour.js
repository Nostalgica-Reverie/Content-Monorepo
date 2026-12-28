// Pearls couldn't be thrown until TU7
ItemEvents.rightClicked('minecraft:ender_pearl', event => {
  if (global.TU < 7) event.cancel()
})

// Nether wart only grew in the Nether until TU9
BlockEvents.randomTick('minecraft:nether_wart', event => {
  if (global.TU < 9 && event.level.dimension != 'minecraft:the_nether') event.cancel()
})

// Fences couldn't be stacked until TU3, or hold a pressure plate until TU5
BlockEvents.placed(event => {
  if (event.block.down.id != 'minecraft:oak_fence') return
  const id = event.block.id
  if (global.TU < 3 && id == 'minecraft:oak_fence') event.cancel()
  if (global.TU < 5 && id.endsWith('_pressure_plate')) event.cancel()
})

// Leaves placed by a player decayed like any others until TU5
BlockEvents.placed(event => {
  if (global.TU < 5 && event.block.id.endsWith('_leaves')) event.block.set(event.block.id, { persistent: 'false' })
})

// Lightning didn't charge creepers until TU5
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent', event => {
  if (global.TU < 5 && event.entity.type == 'minecraft:creeper') event.setCanceled(true)
})
