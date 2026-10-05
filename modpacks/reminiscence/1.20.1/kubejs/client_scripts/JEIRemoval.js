// Contributors: omo50
// Hides removed items from JEI.

// HIDING FROM JEI
JEIEvents.hideItems(event => {

  for (const itemId of itemsToRemove) {

    event.hide(itemId)

  }

})