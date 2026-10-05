// Contributors: Quadruplay, omo50
// Tooltip cleanup for every item: hides attack speed, merges reach lines, drops blank lines.

console.info('Hello, World! (TTFix)');

const bbaliDecrees = {
	hideSpeed: true,		// hides atk spd
	unifyReach: true,		// unifies entity and block reach
	hideBlank: true,		// removes blank lines
	hideWhen: true			// removes the "When in/on slot:" lines
};

ItemEvents.tooltip(tooltip => {
	
	tooltip.addAdvanced(Ingredient.all, (item, advanced, text) => {
		let removals = [];
		let skip = false;
		let bReach = -1.420;
		let eReach = -1.69;
		let r = null;
		
		for (let i = 0; i < text.size(); i++) {
			let line = text.get(i);
			let content = line.string;
			
			if (content.contains("Attack Damage")) {
				if (content.contains("+") && !skip) {
					let match = content.match(/\d+(\.\d+)?/);
					if (match) {
						let orig = parseFloat(match[0]);
						let repl = orig + 1;
						
						text.set(i, Text.of(` ${repl} Attack Damage`).color(0x00AA00));
					}
				} else { // emerald tools keep the 2nd tooltip as a "+X" tooltip
					skip = true;
				}
			} else if (content.contains("Attack Speed") && bbaliDecrees.hideSpeed) {
				removals.unshift(i);
			} else if (content.contains("Entity Reach") && bbaliDecrees.unifyReach) {
				let match = content.match(/\d+(\.\d+)?/) || ["-1.69"];
				eReach = parseFloat(match[0]);
				r = r === null ? i : r;
			} else if (content.contains("Block Reach") && bbaliDecrees.unifyReach) {
				let match = content.match(/\d+(\.\d+)?/) || ["-1.420"];
				bReach = parseFloat(match[0]);
				r = r === null ? i : r;
			} else if (String(content).trim().length == 0 && bbaliDecrees.hideBlank) {
				removals.unshift(i);
			} else if (content.contains("When ") && bbaliDecrees.hideWhen) {
				removals.unshift(i);
			}
			
			if (eReach == bReach && bbaliDecrees.unifyReach) { // if block reach is same as entity reach, then it's just reach
				text.set(r, Text.of(`+${bReach} Reach`).color(0x5555FF));
				bReach = -1.420;
				eReach = -1.69;
				removals.unshift(i);
			}
		}
		
		removals.forEach(i => text.remove(i)); // also removes attack speed thingy
	});
});