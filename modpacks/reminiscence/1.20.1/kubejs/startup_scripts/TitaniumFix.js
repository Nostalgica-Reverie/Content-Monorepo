ForgeEvents.onEvent('net.minecraftforge.event.entity.player.PlayerEvent$BreakSpeed', event => {
  const { entity, state } = event

  const canMineHighTier = [
    'betterend:aeternium_pickaxe',
    'betterend:terminite_pickaxe',
    'aether:gravitite_pickaxe',
    'aether:valkyrie_pickaxe'
  ]

  if (!entity || !state) {
    return
  }

  //KubeJS block wrapper
  const blockState = state.block.defaultBlockState()

  //Get tag which initiates these mechanics
  const hasHighTierTag = blockState
    .getTags()
    .toList()
    .some(tag => tag.location().toString() === 'minecraft:needs_high_tier_tool')

  if (!hasHighTierTag) {
    return
  }

  if (!canMineHighTier.includes(entity.mainHandItem.id)) {
    return
  }

  if (state.id === 'minecraft:bedrock') {
    return
  }

  event.setNewSpeed(event.originalSpeed * 3.0)
})