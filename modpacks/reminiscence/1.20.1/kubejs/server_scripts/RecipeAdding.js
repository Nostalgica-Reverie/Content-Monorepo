//All recipes as of right now are done by datapacks. I will likely gradually convert them here

ServerEvents.recipes(event => {


  event.custom({
      type: "aether:enchanting",
      ingredient: { item: "farmersdelight:rich_soil" },
      result: "aether:quicksoil",
      cookingtime: 150,
    })

  event.shaped('minecraft:ender_chest', [
      'bdb',
      'dad',
      'bdb'
    ],
    {
      b: 'minecraft:obsidian',
      a: 'minecraft:ender_pearl',
      d: 'minecraft:blaze_powder'
    })
    .id('minecraft:ender_chest')

  event.shaped('minecraft:sculk_sensor', [
      'ada',
      'aba',
      'cdc'
    ],
    {
      b: 'minecraft:spider_eye',
      a: 'minecraft:brick',
      c: 'minecraft:smooth_stone',
      d: 'minecraft:redstone'
    })
    .id('minecraft:sculk_sensor')

  event.shaped('minecraft:end_crystal', [
      'bbb',
      'bab',
      'bdb'
    ],
    {
      b: 'minecraft:glass',
      a: 'minecraft:dragon_breath',
      d: 'minecraft:ghast_tear'
    })
    .id('minecraft:end_crystal')

  event.shaped('quark:ender_watcher', [
      'bdb',
      'dad',
      'bdb'
    ],
    {
      b: 'minecraft:obsidian',
      a: 'minecraft:ender_pearl',
      d: 'minecraft:redstone'
    })
    .id('quark:ender_watcher')

  event.shaped('hookshot:longshot', [
      ' ba',
      'ccb',
      'dc '
    ],
    {
      c: 'betterend:aeternium_ingot',
      b: 'minecraft:chain',
      a: 'betterend:terminite_ingot',
      d: 'minecraft:stick'
    })
    .id('hookshot:longshot')

  event.shaped('blockswapper:netherite_block_swapper', [
      'bba',
      ' d ',
      'd  '
    ],
    {
      b: 'minecraft:amethyst_shard',
      a: 'minecraft:netherite_ingot',
      d: 'minecraft:stick'
    })
    .id('blockswapper:netherite_block_swapper')

  event.shaped('minecraft:stonecutter', [
      'aaa',
      'aba',
      'aaa'
    ],
    {
      b: 'minecraft:iron_ingot',
      a: 'minecraft:stone',
    })
    .id('minecraft:stonecutter')

  event.shaped('supplementaries:safe', [
      'aba',
      'b b',
      'aba'
    ],
    {
      b: 'minecraft:netherite_ingot',
      a: 'caverns_and_chasms:silver_ingot',
    })
    .id('supplementaries:safe')

  event.shaped('deep_aether:aerwhale_saddle', [
      '###',
      'AaA'
    ], {
      '#': 'minecraft:leather',
      'A': 'minecraft:amethyst_shard',
      'a': 'kubejs:valkyrie_feather'
    }).id('kubejs:aerwhale_saddle')

  //BY MUTTDUD - FOR THE LOST TRACKS DATAPACK
	event.shapeless(
	Item.of('supplementaries:music_disc_heave_ho', {CustomModelData:5, HideFlags:32, display:{Lore:["\"\\u00a77C418 - Eleven\""]}}).strongNBT(),
		[
			'minecraft:music_disc_11', 			
			'2x minecraft:slime_ball'
		]
	)
	event.shapeless(
	Item.of('supplementaries:music_disc_heave_ho', {CustomModelData:14, HideFlags:32, display:{Lore:["\"\\u00a77Notch - Magnetic Circuit\""]}}).strongNBT(),
		[
			'minecraft:music_disc_cat', 			
			'minecraft:enchanted_golden_apple'
		]
	)

  //FIX BY EMMA
  function oreSmelt(ore, material) {
    event.smelting(material, ore)
    event.blasting(material, ore)
  }
  oreSmelt('kubejs:aquamarine_ore', 'kubejs:aquamarine')
  oreSmelt('kubejs:titanium_ore', 'kubejs:raw_titanium')
  oreSmelt('kubejs:opal_ore', 'betterend:terminite_ingot')



  function foodSmelt(cooked, raw) {
    event.smelting(raw, cooked)
    event.smoking(raw, cooked)
    event.campfireCooking(raw, cooked)
  }
  foodSmelt('kubejs:big_game_meat', 'kubejs:cooked_big_game_meat')
  foodSmelt('kubejs:frog_leg', 'kubejs:cooked_frog_leg')



  //STONECUTTER STUFF
  event.stonecutting('kubejs:fieldstone_bricks', 'kubejs:fieldstone')
  event.stonecutting('kubejs:fieldstone_bricks_stairs', 'kubejs:fieldstone_stairs')
  event.stonecutting('2x kubejs:fieldstone_bricks_slab', 'kubejs:fieldstone_slab')
  event.stonecutting('kubejs:fieldstone_bricks_wall', 'kubejs:fieldstone_wall')

  //HARDENED CLAY RECIPES + COLOR VARIANTS
  const colors = [
    'white','orange','magenta','light_blue','yellow','lime','pink',
    'gray','light_gray','cyan','purple','blue','brown','green','red','black'
  ]

  const allColors = [null, 'white','orange','magenta','light_blue','yellow','lime','pink',
    'gray','light_gray','cyan','purple','blue','brown','green','red','black']

  event.shaped('4x kubejs:hardened_clay', [
    'ab',
    'ba'
  ], {
    a: 'minecraft:terracotta',
    b: 'minecraft:clay_ball'
  })
  .id('kubejs:hardened_clay')
  event.stonecutting(`clayworks:terracotta_bricks`, `kubejs:hardened_clay`)
  event.stonecutting('kubejs:hardened_clay_stairs', 'kubejs:hardened_clay')
  event.stonecutting('2x kubejs:hardened_clay_slab', 'kubejs:hardened_clay')
  event.stonecutting('kubejs:hardened_clay_wall', 'kubejs:hardened_clay')

  colors.forEach(color => {
    event.shaped(`4x kubejs:${color}_hardened_clay`, [
      'ab',
      'ba'
    ], {
      a: `minecraft:${color}_terracotta`,
      b: 'minecraft:clay_ball'
    })
    .id(`kubejs:${color}_hardened_clay`)

    event.shaped(`8x kubejs:${color}_hardened_clay`, [
      'aaa',
      'aba',
      'aaa'
    ], {
      b: `#forge:dyes/${color}`,
      a: 'kubejs:hardened_clay'
    })
    .id(`kubejs:${color}_hardened_clay_alternate`)

    event.shaped(`4x kubejs:${color}_hardened_clay_stairs`, [
      'a  ',
      'aa ',
      'aaa'
    ], {
      a: `kubejs:${color}_hardened_clay`
    })
    .id(`kubejs:${color}_hardened_clay_stairs`)

    event.shaped(`6x kubejs:${color}_hardened_clay_slab`, [
      'aaa'
    ], {
      a: `kubejs:${color}_hardened_clay`
    })
    .id(`kubejs:${color}_hardened_clay_slab`)

    event.shaped(`6x kubejs:${color}_hardened_clay_wall`, [
      'aaa',
      'aaa'
    ], {
      a: `kubejs:${color}_hardened_clay`
    })
    .id(`kubejs:${color}_hardened_clay_wall`)

    event.stonecutting(`clayworks:${color}_terracotta_bricks`, `kubejs:${color}_hardened_clay`)
    event.stonecutting(`kubejs:${color}_hardened_clay_stairs`, `kubejs:${color}_hardened_clay`)
    event.stonecutting(`2x kubejs:${color}_hardened_clay_slab`, `kubejs:${color}_hardened_clay`)
    event.stonecutting(`kubejs:${color}_hardened_clay_wall`, `kubejs:${color}_hardened_clay`)
  })



  allColors.forEach(color => {
    const prefix = color ? `${color}_` : ''

    const input = `kubejs:${prefix}hardened_clay`
    const bricks = `clayworks:${prefix}terracotta_bricks`
    const slab = `clayworks:${prefix}terracotta_brick_slab`
    const stairs = `clayworks:${prefix}terracotta_brick_stairs`
    const wall = `clayworks:${prefix}terracotta_brick_wall`
    
    event.remove({ output: bricks })
    event.remove({ id: `clayworks:chiseled_${prefix}terracotta_bricks_from_${prefix}terracotta_stonecutting` })
    event.remove({ output: slab })
    event.remove({ output: stairs })
    event.remove({ output: wall })

    event.shaped(bricks, [
      'aa',
      'aa'
    ], {
      a: input
    }).id(`kubejs:${prefix}terracotta_bricks`)

    event.shaped(`6x ${slab}`, [
      'aaa'
    ], {
      a: bricks
    }).id(`kubejs:${prefix}terracotta_brick_slab`)

    event.shaped(`4x ${stairs}`, [
      'a  ',
      'aa ',
      'aaa'
    ], {
      a: bricks
    }).id(`kubejs:${prefix}terracotta_brick_stairs`)

    event.shaped(`6x ${wall}`, [
      'aaa',
      'aaa'
    ], {
      a: bricks
    }).id(`kubejs:${prefix}terracotta_brick_wall`)

  })

})