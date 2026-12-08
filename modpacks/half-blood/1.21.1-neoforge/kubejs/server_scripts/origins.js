ServerEvents.generateData('last', event => {
  const attr = (attribute, amount, operation) => ({ type: 'neoorigins:attribute_modifier', attribute, amount, operation: operation || 'add_value' })
  const mult = (attribute, amount) => attr(attribute, amount, 'add_multiplied_base')
  const sp = (school, amount) => attr('spell_power:' + school, amount)
  const effects = list => list.map(e => ({ effect: 'minecraft:' + e[0], amplifier: e[1] }))
  const dash = (icon, power, cooldown) => ({ type: 'neoorigins:active_dash', cooldown_icon: icon, power, cooldown_ticks: cooldown, allow_vertical: true, set_velocity: true })
  const gear = (id, item, enchantments) => ({ type: 'neoorigins:starting_equipment', grant_id: id, item, enchantments: enchantments || [] })
  const lowHp = (threshold, list) => ({ type: 'neoorigins:low_hp_threshold', threshold, effects: effects(list) })
  const onHit = amount => ({ type: 'neoorigins:action_on_event', event: 'hit_dealt', entity_action: { type: 'neoorigins:heal', amount } })
  const ability = (icon, cooldown, action) => ({ type: 'neoorigins:active_ability', cooldown_icon: icon, cooldown_ticks: cooldown, entity_action: action })
  const immune = list => ({ type: 'neoorigins:effect_immunity', effects: list.map(e => 'minecraft:' + e) })
  const hp = amount => attr('minecraft:max_health', amount)
  const armor = amount => attr('minecraft:armor', amount)
  const damage = amount => attr('minecraft:attack_damage', amount)
  const speed = amount => mult('minecraft:movement_speed', amount)

  const classes = {
    knight: ['minecraft:shield', 'high', 'Knight', 'Shields, heavy armor and defensive combat. Reduced mobility.', [
      armor(4), hp(4), attr('minecraft:knockback_resistance', 0.4), speed(-0.1),
      { type: 'neoorigins:modify_damage', direction: 'in', multiplier: 0.85, damage_type: '#minecraft:is_projectile' }
    ]],
    berserker: ['minecraft:netherite_axe', 'high', 'Berserker', 'Heavy weapons and escalating damage as the fight turns. Weaker defenses.', [
      damage(3), hp(6), armor(-3), attr('minecraft:attack_speed', 0.2), lowHp(0.5, [['strength', 1], ['speed', 0]])
    ]],
    duelist: ['minecraft:iron_sword', 'medium', 'Duelist', 'Fast weapons, parrying and precision strikes. Poor crowd control.', [
      attr('minecraft:attack_speed', 0.6), speed(0.1), { type: 'neoorigins:dodge_chance', chance: 0.12 },
      dash('minecraft:iron_sword', 1.6, 60), armor(-2), hp(-2)
    ]],
    ranger: ['minecraft:bow', 'medium', 'Ranger', 'Bows, crossbows, tracking and hunting. Weaker at close range.', [
      gear('ranger_bow', 'minecraft:bow', [{ id: 'minecraft:power', level: 2 }, { id: 'minecraft:unbreaking', level: 2 }]),
      speed(0.08), damage(-1.5), { type: 'neoorigins:night_vision' }
    ]],
    assassin: ['minecraft:fermented_spider_eye', 'medium', 'Assassin', 'Devastating opening strikes that fade fast. Disengage, reset, strike again.', [
      { type: 'neoorigins:simple', name: 'Killing Intent', description: 'Your first melee strike deals 100% bonus damage once rearmed. Rearms after 8 seconds without attacking.' },
      { type: 'neoorigins:simple', name: 'Diminishing Returns', description: 'Follow-up strikes deal 150%, 100%, then 75% of normal damage.' },
      { type: 'neoorigins:simple', name: 'Overextension', description: 'Sustained attacks settle at 65% of normal damage.' },
      dash('minecraft:ender_pearl', 1.4, 100), speed(0.1)
    ]],
    sorcerer: ['minecraft:blaze_rod', 'high', 'Sorcerer', 'Offensive magic and elemental spells. Physically fragile.', [
      sp('fire', 0.25), sp('frost', 0.25), sp('lightning', 0.25), sp('haste', 0.1), hp(-6), armor(-2)
    ]],
    spellblade: ['minecraft:diamond_sword', 'high', 'Spellblade', 'Hybrid melee and magical combat. Slower casting.', [
      damage(1.5), sp('arcane', 0.15), sp('fire', 0.15), sp('haste', -0.1), armor(1)
    ]],
    cleric: ['minecraft:golden_apple', 'medium', 'Cleric', 'Healing, protective magic and holy damage. Lower offensive potential.', [
      sp('healing', 0.3), sp('holy', 0.2), armor(1), damage(-2),
      ability('minecraft:golden_apple', 600, { type: 'neoorigins:heal', amount: 6 })
    ]],
    necromancer: ['minecraft:wither_skeleton_skull', 'high', 'Necromancer', 'Summoning, curses and soul manipulation. Reliant on summons.', [
      sp('soul', 0.25), sp('unholy', 0.2), hp(-4), immune(['wither']),
      { type: 'neoorigins:summon_minion', cooldown_icon: 'minecraft:bone', mob_type: 'minecraft:wither_skeleton', max_count: 3, cooldown_ticks: 600, despawn_ticks: 12000, death_damage: 1.0 },
      { type: 'neoorigins:natural_regen_modifier', multiplier: 0.5 }
    ]],
    bloodmage: ['minecraft:redstone', 'high', 'Bloodmage', 'Sacrificial magic and lifesteal. Risky health management.', [
      sp('blood', 0.3), sp('unholy', 0.1), hp(-6), onHit(1.5), lowHp(0.3, [['strength', 0]])
    ]],
    artificer: ['minecraft:anvil', 'low', 'Artificer', 'Mechanical engineering, crafting and metallurgy. Limited innate combat bonuses.', [
      gear('artificer_wrench', 'create:wrench'), { type: 'neoorigins:break_speed_modifier', multiplier: 1.25 },
      attr('minecraft:block_interaction_range', 1)
    ]],
    alchemist: ['minecraft:brewing_stand', 'low', 'Alchemist', 'Brewing, consumables, ingredients and transmutation. Reliant on preparation.', [
      gear('alchemist_stand', 'minecraft:brewing_stand'), immune(['poison']), attr('minecraft:luck', 1)
    ]],
    wayfarer: ['minecraft:compass', 'low', 'Wayfarer', 'Exploration, traversal and resource gathering. No pronounced combat specialization.', [
      speed(0.1), attr('minecraft:step_height', 0.4), attr('minecraft:jump_strength', 0.1),
      attr('minecraft:fall_damage_multiplier', -0.4), { type: 'neoorigins:break_speed_modifier', multiplier: 1.15 }
    ]]
  }

  const ids = Object.keys(classes)
  ids.forEach((id, order) => {
    const [icon, impact, name, description, powers] = classes[id]
    const refs = powers.map((power, i) => {
      event.json('halfblood:origins/powers/' + id + '_' + i, power)
      return 'halfblood:' + id + '_' + i
    })
    event.json('halfblood:origins/origins/' + id, { name, description, icon, impact, order, powers: refs })
  })

  event.json('halfblood:origins/origin_layers/half_blood', { order: 1, name: 'Class', enabled: true, standalone: true, origins: ids.map(id => 'halfblood:' + id) })
})
