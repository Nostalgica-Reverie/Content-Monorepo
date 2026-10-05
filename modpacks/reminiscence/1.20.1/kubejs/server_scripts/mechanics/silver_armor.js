// Contributors: omo50
// Each worn piece of silver armor clears its own set of negative effects.

PlayerEvents.tick(event => {
  const player = event.player
  if (!player || player.isFake()) return

  const inventory = player.inventory

  // getArmor slot: 0 = boots, 1 = leggings, 2 = chestplate, 3 = helmet
  const silverArmor = [
    { slot: 3, item: 'caverns_and_chasms:silver_helmet', effects: ['minecraft:blindness', 'minecraft:darkness', 'minecraft:nausea'] },
    { slot: 2, item: 'caverns_and_chasms:silver_chestplate', effects: ['minecraft:mining_fatigue', 'minecraft:poison', 'aether:inebriation'] },
    { slot: 1, item: 'caverns_and_chasms:silver_leggings', effects: ['minecraft:wither', 'minecraft:weakness'] },
    { slot: 0, item: 'caverns_and_chasms:silver_boots', effects: ['minecraft:slowness', 'minecraft:levitation'] },
  ]

  silverArmor.forEach(piece => {
    const worn = inventory.getArmor(piece.slot)
    if (worn?.id === piece.item) {
      piece.effects.forEach(effect => player.removeEffect(effect))
    }
  })
})
