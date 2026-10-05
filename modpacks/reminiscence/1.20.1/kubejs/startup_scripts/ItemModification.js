// priority: 20
// Contributors: omo50
// Changes properties (tier, food, stack size, durability, ...) of existing items.

function REMI_setTier(event, ids, level, speed) {
  ids.forEach(function(id) {
    event.modify(id, function(item) {
      item.setTier(tier => {
        tier.level = level

        if (speed !== undefined && speed !== null) {
          tier.speed = speed
        }
      })
    })
  })
}


function REMI_setFood(event, id, nutrition, meat, fast, effects, always) {
  if (typeof nutrition === "undefined") nutrition = null
  if (typeof meat === "undefined") meat = false
  if (typeof fast === "undefined") fast = false
  if (typeof effects === "undefined") effects = []
  if (typeof always === "undefined") always = false

  event.modify(id, function(item) {
    item.foodProperties = function(food) {
      if (nutrition !== null) food.hunger(nutrition)
      if (meat) food.meat()
      if (fast) food.fastToEat()
      if (always) food.alwaysEdible()

      effects.forEach(function(eff) {
        food.effect(eff[0], eff[1], eff[2], eff[3])
      })
    }
  })
}

function REMI_setStack(event, ids, count) {
  ids.forEach(function(id) {
    event.modify(id, function(item) {
      item.maxStackSize = count
    })
  })
}

function REMI_setFireResistant(event, ids, resistant) {
  ids.forEach(function(id) {
    event.modify(id, function(item) {
      item.fireResistant = resistant
    })
  })
}

function REMI_setDurability(event, ids, value) {
  ids.forEach(function(id) {
    event.modify(id, function(item) {
      item.maxDamage = value
    })
  })
}



ItemEvents.modification(event => {
  // GOLD tools upgrade
  REMI_setTier(event, [
    'minecraft:golden_pickaxe',
    'minecraft:golden_axe',
    'minecraft:golden_shovel',
    'minecraft:golden_sword',
    'minecraft:golden_hoe'
  ], 2, 16.0)

  // OPAL (terminite) tools
  REMI_setTier(event, [
    'betterend:terminite_pickaxe',
    'betterend:terminite_axe',
    'betterend:terminite_shovel',
    'betterend:terminite_sword',
    'betterend:terminite_hoe'
  ], 4)

  // TITANIUM (aeternium) tools
  REMI_setTier(event, [
    'betterend:aeternium_pickaxe',
    'betterend:aeternium_axe',
    'betterend:aeternium_shovel',
    'betterend:aeternium_sword',
    'betterend:aeternium_hoe'
  ], 4, 14.0)



  // FOOD CHANGES
  REMI_setFood(event, 'minecraft:rotten_flesh', null, false, false, [
    ['minecraft:poison', 600, 0, 1.0],
    ['minecraft:nausea', 150, 0, 1.0]
  ])
  REMI_setFood(event, 'minecraft:poisonous_potato', null, false, false, [
    ['minecraft:poison', 300, 0, 1.0],
    ['minecraft:nausea', 150, 0, 1.0]
  ])
  REMI_setFood(event, 'minecraft:pufferfish', null, false, false, [
    ['minecraft:poison', 1200, 0, 1.0],
    ['minecraft:nausea', 300, 0, 1.0]
  ])

const REMI_sweets = [
    'minecraft:cookie',
    'farmersdelight:honey_cookie',
    'farmersdelight:sweet_berry_cookie',
    'farmersdelight:apple_pie_slice',
    'farmersdelight:chocolate_pie_slice',
    'farmersdelight:sweet_berry_cheesecake_slice',
    'minecraft:pumpkin_pie',
    'upgrade_aquatic:mulberry_pie',
    'betterend:cave_pumpkin_pie',
    'farmersdelight:cake_slice',
    'farmersdelight:melon_popsicle',
    'farmersdelight:glow_berry_custard',
    'aether:gingerbread_man',
    'aether:candy_cane',
    'supplementaries:candy'
  ]

REMI_sweets.forEach(sweet => {
  REMI_setFood(event, `${sweet}`, null, false, false, [
    ['minecraft:speed', 1800, 0, 1.0]
  ], true)
})

  REMI_setFood(event, 'kubejs:frog_leg', 1, true)
  REMI_setFood(event, 'kubejs:cooked_frog_leg', 6, true)
  REMI_setFood(event, 'kubejs:golden_frog_leg', 12, true, true, [
    ['minecraft:absorption', 1200, 1, 1.0],
    ['minecraft:jump_boost', 600, 1, 1.0]
  ])
  REMI_setFood(event, 'minecraft:golden_carrot', null, false, false, [
    ['minecraft:absorption', 1200, 1, 1.0],
    ['minecraft:night_vision', 600, 1, 1.0]
  ])
  REMI_setFood(event, 'minecraft:glistering_melon_slice', null, false, false, [
    ['minecraft:regeneration', 300, 0, 1.0]
  ])
  REMI_setFood(event, 'kubejs:big_game_meat', 1, true)
  REMI_setFood(event, 'kubejs:cooked_big_game_meat', 1, true)

  ;['kubejs:cherry','kubejs:cranberries','kubejs:plum','kubejs:durian','kubejs:pear','kubejs:chestnut','kubejs:mango']
    .forEach(fruit => REMI_setFood(event, fruit, 1))

  // Remove food props
  REMI_setFood(event, 'immersive_weathering:moss_clump')
  REMI_setFood(event, 'immersive_weathering:icicle')

  // STACK SIZES
  REMI_setStack(event, ['incubation:scrambled_eggs','minecraft:mushroom_stew','minecraft:beetroot_soup','minecraft:rabbit_stew'], 6)
  REMI_setStack(event, ['kubejs:cherry','kubejs:cranberries','kubejs:plum','kubejs:chestnut','kubejs:pear','kubejs:mango','kubejs:durian'], 8)
  REMI_setStack(event, ['minecraft:potion','minecraft:splash_potion','minecraft:lingering_potion'], 6)

  // Fire resistance
  REMI_setFireResistant(event, ['inmis:withered_backpack','inmis:endless_backpack'], true)
  REMI_setFireResistant(event, ['inmis:blazing_backpack'], false)

  // DURABILITY
  REMI_setDurability(event, [
    'minecraft:golden_sword','minecraft:golden_axe','minecraft:golden_pickaxe','minecraft:golden_shovel','minecraft:golden_hoe', 'aether:golden_gloves'
  ], 170)

  REMI_setDurability(event, [
    'deep_aether:skyjade_sword','deep_aether:skyjade_axe','deep_aether:skyjade_pickaxe','deep_aether:skyjade_shovel','deep_aether:skyjade_hoe'
  ], 215)

  REMI_setDurability(event, [
    'betterend:thallasium_sword','betterend:thallasium_axe','betterend:thallasium_pickaxe','betterend:thallasium_shovel','betterend:thallasium_hoe'
  ], 10)

  REMI_setDurability(event, ['farmersdelight:iron_knife'], 400)

  REMI_setDurability(event, [
    'betterend:thallasium_helmet','betterend:thallasium_chestplate','betterend:thallasium_leggings','betterend:thallasium_boots'
  ], 20)

  REMI_setDurability(event, ['minecraft:golden_helmet'], 115)
  REMI_setDurability(event, ['minecraft:golden_chestplate'], 168)
  REMI_setDurability(event, ['minecraft:golden_leggings'], 158)
  REMI_setDurability(event, ['minecraft:golden_boots'], 136)

  REMI_setDurability(event, ['deep_aether:skyjade_helmet'], 185)
  REMI_setDurability(event, ['deep_aether:skyjade_chestplate'], 275)
  REMI_setDurability(event, ['deep_aether:skyjade_leggings'], 260)
  REMI_setDurability(event, ['deep_aether:skyjade_boots'], 200)

  REMI_setDurability(event, ['aether:golden_ring','aether:golden_pendant'], 250)
  REMI_setDurability(event, ['aether:zanite_ring','aether:zanite_pendant'], 432)
  REMI_setDurability(event, ['aether:iron_ring','aether:iron_pendant'], 560)
  REMI_setDurability(event, ['deep_aether:skyjade_ring'], 64)

})