const RULES = ['doInsomnia', 'doPatrolSpawning', 'doTraderSpawning', 'doWardenSpawning']

ServerEvents.loaded(event => {
  const server = event.server
  if (server.persistentData.rekindled) return
  server.persistentData.rekindled = true

  RULES.forEach(rule => server.runCommandSilent(`gamerule ${rule} false`))
  if (global.TU < 5) server.runCommandSilent('gamerule showDeathMessages false')
})
