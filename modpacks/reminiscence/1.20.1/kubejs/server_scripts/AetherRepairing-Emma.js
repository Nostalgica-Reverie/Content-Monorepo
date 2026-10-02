const repairLol = [
  "blockswapper:netherite_block_swapper"
];

ServerEvents.recipes(event => {
  const aetherRepairing = (items, time) =>
    items.forEach(item =>
      event.custom({
        type: "aether:repairing",
        ingredient: { item: item },
        repairTime: time,
      })
    )

  aetherRepairing(repairLol, 2000)

})