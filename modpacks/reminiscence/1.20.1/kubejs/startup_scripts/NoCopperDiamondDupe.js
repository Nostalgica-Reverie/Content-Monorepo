ForgeEvents.onEvent('net.minecraftforge.event.entity.player.PlayerEvent$BreakSpeed', event => {
  const { entity, state } = event

  if (!state || !entity) {
    return
  }

  const blockId = state.block.id
  const item = entity.mainHandItem

  const copperTargets = [
    'minecraft:diamond_ore',
    'minecraft:deepslate_diamond_ore',
    'aether:gravitite_ore'
  ]

  if (item.id === 'bettercopper:copper_pickaxe' && copperTargets.includes(blockId)) {
    event.setNewSpeed(1.0)
    return
  }

  if (!state.hasTag || !state.hasTag('minecraft:needs_diamond_tool')) {
    return
  }
}) 