// Clicking redstone dust did nothing before 1.16. Runs on both sides so the client doesn't flicker.
const TriState = Java.loadClass('net.neoforged.neoforge.common.util.TriState')

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerInteractEvent$RightClickBlock', event => {
  if (event.level.getBlockState(event.pos).block == Blocks.REDSTONE_WIRE) event.setUseBlock(TriState.FALSE)
})
