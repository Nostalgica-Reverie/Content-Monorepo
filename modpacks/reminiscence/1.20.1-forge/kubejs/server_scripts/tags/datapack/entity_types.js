// priority: 803
// Contributors: omo50
// Entity type tag changes ported from the Paxi datapacks. Runs before the other tag scripts, as the datapacks did.

ServerEvents.tags('entity_type', event => {
  event.add('aether:darts', ['aether:golden_dart', 'aether:poison_dart', 'aether:enchanted_dart'])
  event.add('caverns_and_chasms:large_arrows', 'caverns_and_chasms:large_arrow')
})
