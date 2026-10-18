// priority: 760
// Contributors: omo50
// Nugget, ingot and beacon payment tags.

ServerEvents.tags('item', event => {
  event.remove('forge:nuggets/copper', 'caverns_and_chasms:copper_nugget')

  event.remove('forge:ingots/iron', 'betterend:thallasium_ingot')

  const extraIngots = ['betterend:aeternium_ingot', 'betterend:thallasium_ingot', 'kubejs:meteorite_ingot']
  event.remove('c:ingots', 'deep_aether:stratus_ingot')
  event.add('c:ingots', extraIngots)
  event.remove('forge:ingots', 'deep_aether:stratus_ingot')
  event.add('forge:ingots', extraIngots)

  event.remove('minecraft:beacon_payment_items', [
    'deep_aether:skyjade',
    'deep_aether:stratus_ingot',
    'aether:enchanted_gravitite',
  ])
})
