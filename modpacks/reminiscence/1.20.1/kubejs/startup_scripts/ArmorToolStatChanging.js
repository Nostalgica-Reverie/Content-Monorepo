// Contributors: omo50
// Armor and tool attribute changes, ported from CraftTweaker with the same semantics: each item's
// rules run in declaration order, only in their slot (and damage range), and an "add" replaces any
// modifier with the same UUID, so REMI_BASE_ATTACK_UUID replaces an item's base attack damage.

const REMI_AttributeModifier = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeModifier')
const REMI_AttributeOperation = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation')
const REMI_ForgeRegistries = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
const REMI_ResourceLocation = Java.loadClass('net.minecraft.resources.ResourceLocation')
const REMI_UUID = Java.loadClass('java.util.UUID')

const REMI_BASE_ATTACK_UUID = 'CB3F55D3-645C-4F38-A497-9C13A33DB5CF'

const REMI_STAT_ATTACK = 'minecraft:generic.attack_damage'
const REMI_STAT_ARMOR = 'minecraft:generic.armor'
const REMI_STAT_TOUGHNESS = 'minecraft:generic.armor_toughness'
const REMI_STAT_KNOCKBACK_RES = 'minecraft:generic.knockback_resistance'
const REMI_STAT_LUCK = 'minecraft:generic.luck'
const REMI_STAT_SPEED = 'minecraft:generic.movement_speed'
const REMI_STAT_SWIM_SPEED = 'forge:swim_speed'
const REMI_STAT_MINING_SPEED = 'puffish_attributes:mining_speed'
const REMI_STAT_RANGED_DAMAGE = 'puffish_attributes:ranged_damage'
const REMI_STAT_WEAKNESS_AURA = 'caverns_and_chasms:weakness_aura'

// item id -> ordered list of rules
const REMI_STAT_RULES = {}

function REMI_statRule(item, rule) {
  (REMI_STAT_RULES[item] = REMI_STAT_RULES[item] || []).push(rule)
}
function REMI_statRemove(item, attribute, slot) {
  REMI_statRule(item, { type: 'remove', attribute: attribute, slot: slot })
}
function REMI_statAdd(item, attribute, uuid, name, amount, slot, minDamage, maxDamage) {
  REMI_statRule(item, {
    type: 'add', attribute: attribute, uuid: uuid, name: name, amount: amount, slot: slot,
    minDamage: minDamage, maxDamage: maxDamage,
  })
}

// Replaces the base attack damage of a main-hand weapon/tool.
function REMI_weaponDamage(item, name, amount) {
  REMI_statAdd(item, REMI_STAT_ATTACK, REMI_BASE_ATTACK_UUID, name, amount, 'mainhand')
}

const REMI_STAT_ARMOR_PIECES = [['helmet', 'head'], ['chestplate', 'chest'], ['leggings', 'legs'], ['boots', 'feet']]

// For each piece `mod:material_{helmet,chestplate,leggings,boots}`: remove `removes`, then apply `adds`.
// adds: [attribute, [[uuid, name, amount] for helmet, chestplate, leggings, boots]]
function REMI_armorSet(mod, material, removes, adds) {
  REMI_STAT_ARMOR_PIECES.forEach((piece, i) => {
    const item = `${mod}:${material}_${piece[0]}`
    removes.forEach(attribute => REMI_statRemove(item, attribute, piece[1]))
    adds.forEach(add => {
      const modifier = add[1][i]
      REMI_statAdd(item, add[0], modifier[0], modifier[1], modifier[2], piece[1])
    })
  })
}

// Damage-dependent armor toughness: tiers = [[[minDamage, maxDamage, uuid, name] per piece], amount]
function REMI_damagedToughness(mod, material, tiers) {
  tiers.forEach(tier => {
    REMI_STAT_ARMOR_PIECES.forEach((piece, i) => {
      const t = tier[0][i]
      REMI_statAdd(`${mod}:${material}_${piece[0]}`, REMI_STAT_TOUGHNESS, t[2], t[3], tier[1], piece[1], t[0], t[1])
    })
  })
}

// ---- Aether weapons ----
REMI_weaponDamage('aether:valkyrie_lance', 'aether_sword_buff', 5.5)
REMI_weaponDamage('aether:valkyrie_axe', 'aether_axe_nerf', 3.0)
REMI_weaponDamage('aether:zanite_sword', 'aether_sword_buff2', 6.0)
REMI_weaponDamage('aether:zanite_axe', 'aether_axe_nerf2', 5.0)
REMI_weaponDamage('aether:gravitite_sword', 'aether_sword_buff3', 7.0)
REMI_weaponDamage('aether:gravitite_axe', 'aether_axe_nerf3', 6.0)
REMI_weaponDamage('aether:skyroot_sword', 'aether_sword_buff4', 4.0)
REMI_weaponDamage('aether:skyroot_axe', 'aether_axe_nerf4', 3.0)
REMI_weaponDamage('aether:holystone_sword', 'aether_sword_buff5', 5.0)
REMI_weaponDamage('aether:holystone_axe', 'aether_axe_nerf5', 4.0)

// ---- BetterEnd weapons ----
REMI_weaponDamage('betterend:thallasium_sword', 'betterend_sword_buff', 14)
REMI_weaponDamage('betterend:thallasium_axe', 'betterend_axe_nerf', 4.5)
REMI_weaponDamage('betterend:terminite_sword', 'betterend_sword_buff2', 8.0)
REMI_weaponDamage('betterend:terminite_axe', 'betterend_axe_nerf2', 7.0)
REMI_weaponDamage('betterend:aeternium_sword', 'betterend_sword_buff3', 11)
REMI_weaponDamage('betterend:aeternium_axe', 'betterend_axe_nerf3', 10)

// ---- BetterEnd armor ----
REMI_armorSet('betterend', 'thallasium', [REMI_STAT_ARMOR], [
  [REMI_STAT_ARMOR, [
    ['0a67f499-a8fa-4924-b7fc-0698e4fa5ba7', 'bismuth buff31', 5.0],
    ['3b34a921-e1a6-4ac3-bc9f-2aa26f9e32a7', 'bismuth buff41', 10.0],
    ['86e8dad6-2c8c-465a-8d3e-b9b5e15a218d', 'bismuth buff51', 8.0],
    ['23ce10da-5975-45e9-91aa-9321beb05d47', 'bismuth buff61', 5.0],
  ]],
  [REMI_STAT_TOUGHNESS, [
    ['56dcfc81-20a7-4754-8ad4-8fc7971199e9', 'bismuth buff7', 4.0],
    ['b3bd6d3c-dd68-499b-be97-a3847ba75e82', 'bismuth buff8', 4.0],
    ['cbe6d3e0-6b57-427f-9b60-c6b8663ea07b', 'bismuth buff9', 4.0],
    ['33f0d05d-53b8-4327-a0f8-968ffb7ce2b2', 'bismuth buff10', 4.0],
  ]],
])

REMI_armorSet('betterend', 'terminite', [REMI_STAT_ARMOR, REMI_STAT_TOUGHNESS], [
  [REMI_STAT_ARMOR, [
    ['006fe424-c839-4669-be9e-29afe68d5205', 'bismuth buff3', 4.0],
    ['2061dfb8-eafd-4759-9816-39da22469f08', 'bismuth buff4', 9.0],
    ['d7b00ce7-b240-4a7e-bee0-fdf778e5f072', 'bismuth buff5', 7.0],
    ['ed13ac91-1d8c-4a7b-ab26-169cd38514d3', 'bismuth buff6', 4.0],
  ]],
  [REMI_STAT_TOUGHNESS, [
    ['043cae4b-c5ce-4bc8-a062-f948085092d6', 'bismuth buff7', 4.0],
    ['84f586a4-d2a8-4122-86be-d3539192ce41', 'bismuth buff8', 4.0],
    ['ef42226c-dda7-48b1-a071-4df04c2498bb', 'bismuth buff9', 4.0],
    ['e8edb83f-5ade-4f48-b3bf-d291f13b04c8', 'bismuth buff10', 4.0],
  ]],
])

REMI_armorSet('betterend', 'aeternium', [REMI_STAT_ARMOR, REMI_STAT_TOUGHNESS, REMI_STAT_KNOCKBACK_RES], [
  [REMI_STAT_ARMOR, [
    ['c82dfac0-4baa-45b5-8654-d18935c0e3bc', 'bismuth buff30', 5.5],
    ['d968a33a-0957-4d55-9f88-8becf858d10a', 'bismuth buff40', 10.5],
    ['91936fe9-0ad6-4d37-b891-74125645a74c', 'bismuth buff50', 8.5],
    ['538f75d6-9c25-4043-a7af-4b213c8e8c93', 'bismuth buff60', 5.5],
  ]],
  [REMI_STAT_TOUGHNESS, [
    ['2381dab1-1fca-42e3-b131-eab1d8bb83b2', 'bismuth buff7', 5.0],
    ['597bc252-2957-42ab-968d-05c6f193ddf9', 'bismuth buff8', 5.0],
    ['a14228e6-d9a6-4c4d-8a0b-c7eb1a964cd2', 'bismuth buff9', 5.0],
    ['dd84c19b-2cb0-417e-ba89-452cf4e419ab', 'bismuth buff10', 5.0],
  ]],
])

// ---- Gold ----
REMI_weaponDamage('minecraft:golden_sword', 'gold buff', 6.5)
REMI_weaponDamage('minecraft:golden_axe', 'gold buff2', 5.5)

REMI_armorSet('minecraft', 'golden', [REMI_STAT_ARMOR], [
  [REMI_STAT_ARMOR, [
    ['cf3f55d3-645c-4f38-a497-9c13a33db5cf', 'gold buff3', 3.0],
    ['cc3f55d3-645c-4f38-a497-9c13a33db5cf', 'gold buff4', 8.0],
    ['c43f55d3-645c-4f38-a497-9c13a33db5cf', 'gold buff5', 6.0],
    ['ce3f55d3-645c-4f38-a497-9c13a33db5cf', 'gold buff6', 3.0],
  ]],
  [REMI_STAT_LUCK, [
    ['3cb67a1b-45e9-414a-8b75-abd19f72ebf8', 'gold buff7', 0.25],
    ['5cb3f3f7-ad31-4f3a-b29f-c7faf3cf1c79', 'gold buff8', 0.25],
    ['57b7afd4-60bc-4a1c-997a-67dd29938466', 'gold buff9', 0.25],
    ['7eda9177-b81a-4338-a22a-5481bc88d7ef', 'gold buff10', 0.25],
  ]],
])

// ---- Netherite ----
REMI_armorSet('minecraft', 'netherite', [REMI_STAT_ARMOR, REMI_STAT_KNOCKBACK_RES], [
  [REMI_STAT_ARMOR, [
    ['cf3f55d3-645c-4f38-a497-9c13a33db5cf', 'netherite buff', 4.0],
    ['cc3f55d3-645c-4f38-a497-9c13a33db5cf', 'netherite buff2', 9.0],
    ['c43f55d3-645c-4f38-a497-9c13a33db5cf', 'netherite buff3', 7.0],
    ['ce3f55d3-645c-4f38-a497-9c13a33db5cf', 'netherite buff4', 4.0],
  ]],
])

// ---- Obsidian (Aether) ----
REMI_armorSet('aether', 'obsidian', [], [
  [REMI_STAT_KNOCKBACK_RES, [
    ['09fbef04-e612-4653-94e1-eaae5f7b5809', 'obsidian buff', 0.3],
    ['2bc72f66-4a77-44fb-8c4f-c2eedd42cfef', 'obsidian buff2', 0.3],
    ['1f018787-4785-4be6-86dd-b8bcb0cc910b', 'obsidian buff3', 0.3],
    ['399d9698-8dbf-4865-a78a-5a0d53d3d9c9', 'obsidian buff4', 0.3],
  ]],
])

// ---- Leather ----
REMI_armorSet('minecraft', 'leather', [], [
  [REMI_STAT_SPEED, [
    ['cf3f55d3-645c-4f38-a497-9c13a33db5cf', 'leather buff', 0.005],
    ['cc3f55d3-645c-4f38-a497-9c13a33db5cf', 'leather buff2', 0.005],
    ['c43f55d3-645c-4f38-a497-9c13a33db5cf', 'netherite buff3', 0.005],
    ['ce3f55d3-645c-4f38-a497-9c13a33db5cf', 'leather buff4', 0.005],
  ]],
])

// ---- Farmer's Delight ----
REMI_statRemove('farmersdelight:skillet', REMI_STAT_ATTACK, 'mainhand')
REMI_weaponDamage('farmersdelight:skillet', 'skilletnerf', 3.0)

// ---- Copper ----
REMI_armorSet('bettercopper', 'copper', [REMI_STAT_ARMOR], [
  [REMI_STAT_ARMOR, [
    ['18b389ff-07ab-4e93-8475-e928f3162284', 'copper nerf', 1.0],
    ['d1a442d4-a125-4675-8bb0-b1e133d5a3cb', 'copper nerf 3', 4.0],
    ['b67a31aa-05f0-4850-9194-d929ce3bfad6', 'copper nerf 4', 3.0],
    ['8aa6d483-d8c6-47b9-a299-fc2742f1867a', 'copper nerf 2', 1.0],
  ]],
  [REMI_STAT_MINING_SPEED, [
    ['6ca0655f-18a0-4942-9883-99550ec79609', 'copper mining 1', 0.55],
    ['5058f64c-4446-4a6a-af90-f68257ac56ed', 'copper mining 2', 0.55],
    ['89ca7889-104b-462d-9ed4-b8556de360d6', 'copper mining 3', 0.55],
    ['3ed0587a-b2d1-49be-a337-8507e34ab710', 'copper mining 4', 0.55],
  ]],
])
REMI_weaponDamage('bettercopper:copper_sword', 'copper nerf 5', 5.5)
REMI_weaponDamage('bettercopper:copper_axe', 'copper nerf 6', 4.5)

// ---- Necromium ("bone armor") ----
REMI_armorSet('caverns_and_chasms', 'necromium', [REMI_STAT_ARMOR, REMI_STAT_TOUGHNESS, REMI_STAT_WEAKNESS_AURA], [
  [REMI_STAT_ARMOR, [
    ['aff43d16-27ab-43f9-b06d-86115e8556b0', 'bone1', 1],
    ['641000a6-424a-4b6e-881b-f80c2ee67829', 'bone2', 3],
    ['7d181cef-3e54-44bc-a244-89c8bfc81d4c', 'bone3', 2],
    ['8299a4b0-84a5-4fef-b5b4-7b15355d0d21', 'bone4', 1],
  ]],
  [REMI_STAT_RANGED_DAMAGE, [
    ['e5f59507-157a-4511-a56c-a72582389cdc', 'bone12', 1],
    ['7825201f-fef4-4966-a86a-17a42ddca7fb', 'bone22', 1],
    ['803a208f-0ccc-453f-8bde-20a4c7835222', 'bone32', 1],
    ['abc1bb75-c374-4f1d-b0ec-a21fb1b42372', 'bone42', 1],
  ]],
])

// ---- Neptune ("aquamarine") ----
REMI_armorSet('aether', 'neptune', [], [
  [REMI_STAT_SWIM_SPEED, [
    ['b227b700-8a9d-4820-b829-9b50ec9437f9', 'aquamarine1', 0.15],
    ['ab08d37f-49fa-4389-a74c-2f5f3ddfef1a', 'aquamarine2', 0.15],
    ['4e0d4822-5543-496e-837e-e279a0029e36', 'aquamarine3', 0.15],
    ['c4022598-4416-4896-b6f1-c5e16c890fcc', 'aquamarine4', 0.15],
  ]],
])

// ---- Zanite ("tanzanite"): stronger as durability goes down ----
REMI_damagedToughness('aether', 'zanite', [
  [[
    [42, 82, '0280949e-f861-4e63-b229-de4b7b94a022', 'zanitebroken1a'],
    [60, 119, '69c4a598-ab98-4aa1-a116-5745e1b92159', 'zanitebroken1b'],
    [57, 112, '7b17be3c-224d-4d50-80d3-6f9f123a58fb', 'zanitebroken1c'],
    [48, 96, '6c5d56c4-958d-43e0-9e0f-6478936789bb', 'zanitebroken1d'],
  ], 1],
  [[
    [83, 123, 'c61f9eb2-52c9-475c-928d-fca339a913d8', 'zanitebroken2a'],
    [120, 179, '7adf8360-ad53-4e9c-8844-e3755a697ef7', 'zanitebroken2b'],
    [113, 168, 'aa60df27-9560-4a93-a70c-237741dd7207', 'zanitebroken2c'],
    [97, 145, 'bc76a940-3919-4cb3-a194-20a4a4eec148', 'zanitebroken2d'],
  ], 1.5],
  [[
    [124, 165, '2d6d7e18-f7ec-4169-8bcd-613753e83f03', 'zanitebroken3a'],
    [180, 240, 'abecb79b-b2cc-45fe-a513-926f1b0354b9', 'zanitebroken3b'],
    [169, 225, 'e1ff7299-1bac-4e46-a4f8-88f2bdea8e2e', 'zanitebroken3c'],
    [146, 195, '5f9adc46-c6ec-4083-91a5-a421615f868c', 'zanitebroken3d'],
  ], 2],
])

// ---- Skyjade ("emerald"): weaker as durability goes down ----
REMI_damagedToughness('deep_aether', 'skyjade', [
  [[
    [93, 139, '0280949e-f861-4e63-b229-de4b7b94a022', 'emeraldbroken1a'],
    [137, 206, '69c4a598-ab98-4aa1-a116-5745e1b92159', 'emeraldbroken1b'],
    [130, 195, '7b17be3c-224d-4d50-80d3-6f9f123a58fb', 'emeraldbroken1c'],
    [100, 150, '6c5d56c4-958d-43e0-9e0f-6478936789bb', 'emeraldbroken1d'],
  ], 1],
  [[
    [47, 92, 'c61f9eb2-52c9-475c-928d-fca339a913d8', 'emeraldbroken2a'],
    [68, 136, '7adf8360-ad53-4e9c-8844-e3755a697ef7', 'emeraldbroken2b'],
    [65, 129, 'aa60df27-9560-4a93-a70c-237741dd7207', 'emeraldbroken2c'],
    [50, 99, 'bc76a940-3919-4cb3-a194-20a4a4eec148', 'emeraldbroken2d'],
  ], 1.5],
  [[
    [0, 46, '2d6d7e18-f7ec-4169-8bcd-613753e83f03', 'emeraldbroken3a'],
    [0, 67, 'abecb79b-b2cc-45fe-a513-926f1b0354b9', 'emeraldbroken3b'],
    [0, 64, 'e1ff7299-1bac-4e46-a4f8-88f2bdea8e2e', 'emeraldbroken3c'],
    [0, 49, '5f9adc46-c6ec-4083-91a5-a421615f868c', 'emeraldbroken3d'],
  ], 2],
])

// ---- Event handler ----

// Attributes and modifiers are resolved once, on first use (registries are frozen by then).
let REMI_statRulesResolved = false
function REMI_resolveStatRules() {
  Object.keys(REMI_STAT_RULES).forEach(item => {
    REMI_STAT_RULES[item] = REMI_STAT_RULES[item].filter(rule => {
      rule.attributeObj = REMI_ForgeRegistries.ATTRIBUTES.getValue(new REMI_ResourceLocation(rule.attribute))
      if (!rule.attributeObj) {
        console.warn(`[ArmorToolStatChanging] Unknown attribute ${rule.attribute} for ${item}, skipping`)
        return false
      }
      if (rule.type === 'add') {
        rule.modifier = new REMI_AttributeModifier(REMI_UUID.fromString(rule.uuid), rule.name, rule.amount, REMI_AttributeOperation.ADDITION)
      }
      return true
    })
  })
  REMI_statRulesResolved = true
}

ForgeEvents.onEvent('net.minecraftforge.event.ItemAttributeModifierEvent', event => {
  const stack = event.getItemStack()
  if (stack.isEmpty()) return
  if (!REMI_statRulesResolved) REMI_resolveStatRules()
  const rules = REMI_STAT_RULES[stack.id]
  if (!rules) return

  const slot = event.getSlotType().getName()
  const damage = stack.getDamageValue()

  rules.forEach(rule => {
    if (rule.slot !== slot) return
    if (rule.minDamage !== undefined && (damage < rule.minDamage || damage > rule.maxDamage)) return

    if (rule.type === 'remove') {
      event.removeAttribute(rule.attributeObj)
    } else {
      if (event.getModifiers().containsEntry(rule.attributeObj, rule.modifier)) {
        event.removeModifier(rule.attributeObj, rule.modifier)
      }
      event.addModifier(rule.attributeObj, rule.modifier)
    }
  })
})
