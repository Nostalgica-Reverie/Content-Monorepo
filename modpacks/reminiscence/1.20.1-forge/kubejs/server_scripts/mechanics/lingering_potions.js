// Contributors: omo50

const REMI_LINGERING_CLOUD = '{Duration:500,WaitTime:5,ReapplicationDelay:10,Radius:5.0f,RadiusPerTick:-0.006f,DurationOnUse:0,RadiusOnUse:-0.060f}'

EntityEvents.spawned('minecraft:area_effect_cloud', event => {
  const cloud = event.entity
  if (cloud.tags.contains('data_set')) return

  const nbt = cloud.nbt
  if (nbt.getString('Particle') == 'minecraft:dragon_breath') return
  const effects = nbt.getList('Effects', 10)
  for (let i = 0; i < effects.size(); i++) {
    if (effects.getCompound(i).getByte('Id') == 15) return
  }

  cloud.mergeNbt(REMI_LINGERING_CLOUD)
  cloud.addTag('data_set')
})
