// Contributors: omori50
// sl_assets overrides these mobs with textures from an older Naturalist whose UV layout
// doesn't match Naturalist 2.0.5's models, so they render scrambled. Block every spawn source.
const BROKEN_NATURALIST_MOBS = [
    'naturalist:bass',
    'naturalist:bear',
    'naturalist:boar',
    'naturalist:butterfly',
    'naturalist:catfish',
    'naturalist:lion',
    'naturalist:snail',
    'naturalist:snake'
]

BROKEN_NATURALIST_MOBS.forEach(mob => {
    EntityEvents.spawned(mob, event => event.cancel())
})
