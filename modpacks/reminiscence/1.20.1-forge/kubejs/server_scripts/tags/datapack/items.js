// priority: 805
// Contributors: omo50
// Item tag changes ported from the Paxi datapacks. Runs before the other tag scripts, as the datapacks did.

ServerEvents.tags('item', event => {
  event.add('betterend:can_break_end_portal_frames', [
    'betterend:terminite_pickaxe',
    'betterend:aeternium_pickaxe',
  ])
  event.add('immersive_weathering:bark', 'farmersdelight:tree_bark')
  event.add('supplementaries:shulker_blacklist', '#inmis:backpacks')

  // Tags other data refers to by id; get() creates them if no mod does.
  const created = [
    'blueprint:cat_food',
    'blueprint:chicken_food',
    'blueprint:ocelot_food',
    'blueprint:pig_food',
    'blueprint:strider_food',
    'blueprint:strider_tempt_items',
    'minecraft:aeternium_pickaxe',
    'minecraft:end_portal_frame',
    'minecraft:feast',
    'minecraft:fingerfood',
    'minecraft:goaway',
    'minecraft:gross',
    'minecraft:hearty',
    'minecraft:lightweight',
    'minecraft:meal',
    'minecraft:nether_planks',
    'minecraft:special',
    'minecraft:sweet',
    'minecraft:terminite_pickaxe',
    'modernminecarts:copper_templates',
  ]
  created.forEach(tag => event.get(tag))
})
