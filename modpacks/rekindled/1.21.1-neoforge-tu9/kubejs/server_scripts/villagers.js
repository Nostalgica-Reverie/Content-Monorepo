// Replaces the first two handlers of behaviour.js. Until TU12 villagers only wandered about like animals:
// no doors, beds, jobs, breeding or picking things up.
const VillagerFloatGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.FloatGoal')
const VillagerPanicGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.PanicGoal')
const VillagerStrollGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal')
const VillagerLookGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.LookAtPlayerGoal')
const VillagerIdleGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.RandomLookAroundGoal')
const PlayerClass = Java.loadClass('net.minecraft.world.entity.player.Player')

ItemEvents.entityInteracted(event => {
  if (event.target.type == 'minecraft:villager') event.cancel()
})

EntityEvents.spawned('minecraft:villager', event => {
  const villager = event.entity
  // Loading data rebuilds the brain, so this comes first
  villager.mergeNbt({ VillagerData: { profession: 'minecraft:farmer', type: 'minecraft:plains', level: 2 } })
  villager.brain.removeAllBehaviors()
  villager.setCanPickUpLoot(false)
  villager.navigation.setCanOpenDoors(false)
  villager.goalSelector.addGoal(0, new VillagerFloatGoal(villager))
  villager.goalSelector.addGoal(1, new VillagerPanicGoal(villager, 0.62))
  villager.goalSelector.addGoal(2, new VillagerStrollGoal(villager, 0.5))
  villager.goalSelector.addGoal(3, new VillagerLookGoal(villager, PlayerClass, 6))
  villager.goalSelector.addGoal(4, new VillagerIdleGoal(villager))
})
