// priority: 750
// Contributors: omo50
// Backpack and Curios slot tags.

ServerEvents.tags('item', event => {
  const backpacks = [
    'inmis:frayed_backpack',
    'inmis:plated_backpack',
    'inmis:gilded_backpack',
    'inmis:bejeweled_backpack',
    'inmis:blazing_backpack',
    'inmis:withered_backpack',
    'inmis:endless_backpack',
  ]
  const shields = ['aether:shield_of_repulsion', 'deep_aether:wind_shield']

  event.add('inmis:backpacks', backpacks)
  event.add('curios:back', backpacks)
  event.add('curios:charm', shields)
  event.remove('curios:body', shields)
})
