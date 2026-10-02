//Used to be for End Portal Frames but due to recent changes its now Mantle, GG
ForgeEvents.onEvent('net.minecraftforge.event.entity.player.PlayerEvent$BreakSpeed', event => {
  const { entity, state } = event

  if (!state.block.id.equals('kubejs:mantle')) return
  const item = entity.mainHandItem

  if (!item.hasTag('minecraft:can_break_mantle')) {
    event.setNewSpeed(0)
  }
})