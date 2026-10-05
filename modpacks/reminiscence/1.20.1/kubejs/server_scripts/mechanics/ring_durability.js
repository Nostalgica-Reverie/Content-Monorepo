// Contributors: omo50
// Amethyst (aether:iron_ring) and lapis (aether:golden_ring) rings lose durability when used.

// Iron ring: damaged when the player breaks a block
BlockEvents.broken(event => {
  const player = event.player
  if (!player || player.level.isClientSide()) return
  if (player.isCreative()) return

  REMI_damageRings(player, 'aether:iron_ring')
})

// Golden ring: damaged when the player throws a splash or lingering potion
EntityEvents.spawned(event => {
  const entityTypeName = event.entity.getType().toString()
  if (entityTypeName !== 'minecraft:potion' && entityTypeName !== 'minecraft:lingering_potion') return

  const owner = event.entity.getOwner()
  if (!owner || !owner.isPlayer()) return
  if (owner.level.isClientSide()) return

  REMI_damageRings(owner, 'aether:golden_ring')
})
