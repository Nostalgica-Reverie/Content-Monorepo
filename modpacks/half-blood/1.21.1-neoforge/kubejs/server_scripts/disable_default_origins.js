ServerEvents.generateData('last', event => {
  ;['origin', 'class'].forEach(layer => {
    event.json('neoorigins:origins/origin_layers/' + layer, { replace: true, enabled: false, hidden: true, order: 99, name: 'origins.layer.' + layer, origins: [] })
  })
})
