// Contributors: omo50
// Block break-speed rules. These are three separate listeners on the same event: each can set
// the new speed, so where they overlap the LAST one wins. Keep them in this order.

// 1. Copper pickaxes mine diamond and gravitite ore at a fixed slow speed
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
})

// 2. Only tools tagged #minecraft:can_break_mantle can mine the mantle
ForgeEvents.onEvent('net.minecraftforge.event.entity.player.PlayerEvent$BreakSpeed', event => {
  const { entity, state } = event

  if (!state.block.id.equals('kubejs:mantle')) return
  const item = entity.mainHandItem

  if (!item.hasTag('minecraft:can_break_mantle')) {
    event.setNewSpeed(0)
  }
})

// 3. High-tier pickaxes mine #minecraft:needs_high_tier_tool blocks 3x faster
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

  // KubeJS block wrapper
  const blockState = state.block.defaultBlockState()

  // Get tag which initiates these mechanics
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
