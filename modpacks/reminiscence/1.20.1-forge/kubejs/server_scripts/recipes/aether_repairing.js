// priority: 900
// Contributors: Emma, omo50
// Lets these items be repaired in the Aether altar.

ServerEvents.recipes(event => {
  const aetherRepairing = (items, time) =>
    items.forEach(item =>
      event.custom({
        type: 'aether:repairing',
        ingredient: { item: item },
        repairTime: time,
      })
    )

  aetherRepairing(['blockswapper:netherite_block_swapper'], 2000)
})
