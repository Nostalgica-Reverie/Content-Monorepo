// priority: 1000
// Contributors: omo50
// Shared Curios helpers for server scripts.

const REMI_CuriosApi = Java.loadClass('top.theillusivec4.curios.api.CuriosApi')
const REMI_ItemStack = Java.loadClass('net.minecraft.world.item.ItemStack')

// Damages every `ringId` in the player's ring slots by 1, breaking it at max damage
function REMI_damageRings(player, ringId) {
  const inventory = REMI_CuriosApi.getCuriosInventory(player).orElse(null)
  if (!inventory) return

  const ringHandler = inventory.getStacksHandler('ring').orElse(null)
  if (!ringHandler) return

  const stacks = ringHandler.getStacks()
  const slots = stacks.getSlots()

  for (let i = 0; i < slots; i++) {
    const stack = stacks.getStackInSlot(i)
    if (!stack.isEmpty() && stack.id === ringId) {
      const damagedStack = stack.copy()
      const damage = damagedStack.getDamageValue() + 1
      damagedStack.setDamageValue(damage)

      if (damage >= damagedStack.getMaxDamage()) {
        stacks.setStackInSlot(i, REMI_ItemStack.EMPTY)
      } else {
        stacks.setStackInSlot(i, damagedStack)
      }
    }
  }
}
