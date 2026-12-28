// What bone meal couldn't be used on yet
const UNGROWN = ['minecraft:sugar_cane', 'minecraft:dandelion', 'minecraft:poppy', 'minecraft:short_grass', 'minecraft:fern', 'minecraft:lily_pad']
const MUSHROOMS = ['minecraft:brown_mushroom', 'minecraft:red_mushroom']

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.BonemealEvent', event => {
  const id = String(event.state.block.id)
  if (UNGROWN.includes(id) || (global.TU < 5 && MUSHROOMS.includes(id))) event.setCanceled(true)
})

// Nothing grew from bone meal under water
BlockEvents.rightClicked(event => {
  if (event.block.id == 'minecraft:grass_block') return
  if (event.item.id == 'minecraft:bone_meal' && event.block.offset(event.facing).id == 'minecraft:water') event.cancel()
})

// Pumpkins were never carved: they grew with a face
BlockEvents.rightClicked('minecraft:pumpkin', event => {
  if (event.item.id == 'minecraft:shears') event.cancel()
})

// A cake had six slices until TU31, each worth three health points before hunger
BlockEvents.rightClicked('minecraft:cake', event => {
  const block = event.block
  const player = event.player
  if (global.TU < 5 && player.health < player.maxHealth) player.heal(1)
  if (block.properties.get('bites') != '5') return
  event.server.scheduleInTicks(1, () => {
    let now = block.level.getBlock(block.pos)
    if (now.id == 'minecraft:cake' && now.properties.get('bites') == '6') now.set('minecraft:air')
  })
})

// Beds only set the spawn point of a player who could sleep in them
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent', event => {
  if (!event.isForced() && event.newSpawn && event.entity.level.isDay()) event.setCanceled(true)
})
