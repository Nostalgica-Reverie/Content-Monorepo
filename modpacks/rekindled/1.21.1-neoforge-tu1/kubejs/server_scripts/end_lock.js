// The End opened in TU9
BlockEvents.rightClicked('minecraft:end_portal_frame', event => {
  if (global.TU < 9 && event.item.id == 'minecraft:ender_eye') event.cancel()
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent', event => {
  if (global.TU < 9 && event.dimension.location() == 'minecraft:the_end') event.setCanceled(true)
})
