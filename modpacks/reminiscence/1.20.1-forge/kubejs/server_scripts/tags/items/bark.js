// priority: 690
// Contributors: omo50
// Immersive Weathering bark/scales: wipe the tags, then add Farmer's Delight tree bark.

ServerEvents.tags('item', event => {
  event.removeAll('immersive_weathering:bark')
  event.removeAll('immersive_weathering:scales')

  event.add('immersive_weathering:bark', 'farmersdelight:tree_bark')
  event.add('immersive_weathering:scales', 'farmersdelight:tree_bark')
})
