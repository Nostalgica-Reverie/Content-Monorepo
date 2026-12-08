const ASSASSIN_CURVE = [2, 1.5, 1, 0.75, 0.65]
const ASSASSIN_REARM_TICKS = 160

EntityEvents.beforeHurt(event => {
  const attacker = event.source.actual
  if (!attacker || !attacker.player || event.source.immediate !== attacker) return
  if (!NeoOrigins.hasPower(attacker, 'halfblood:assassin_0')) return

  const data = attacker.persistentData
  const now = event.level.time
  if (now - data.getLong('hb_assassin_last') > ASSASSIN_REARM_TICKS) data.putInt('hb_assassin_hits', 0)

  const hits = data.getInt('hb_assassin_hits')
  event.damage *= ASSASSIN_CURVE[Math.min(hits, ASSASSIN_CURVE.length - 1)]
  data.putInt('hb_assassin_hits', hits + 1)
  data.putLong('hb_assassin_last', now)
})
