--!pw caps=read:git,read:workspace,read:fs

local ci = require("@pw/ci")
local json = require("@pw/json")
local monorepo = require("@ws/monorepo")

local base, head = ...
assert(type(base) == "string" and base ~= "", "usage: run publish-plan -- <base> [head]")
head = head or "HEAD"

local changes = ci.changes(base, head)
local publish = json.array()
local skipped = json.array()
for directory, entry in pw.sorted(changes.projects) do
	if entry.reasons.changed then
		local why = nil
		local bump = nil
		if not monorepo.published(entry.project) then
			why = "base project"
		else
			bump = monorepo.bump(base, head, entry.project)
			if bump == nil then
				why = "no version bump"
			end
		end
		if why then
			local item = json.object()
			json.set(item, "directory", directory)
			json.set(item, "why", why)
			json.push(skipped, item)
		else
			local item = json.object()
			json.set(item, "directory", directory)
			json.set(item, "manifest", directory .. "/manifest.json")
			json.set(item, "from", bump.from or "")
			json.set(item, "to", bump.to or "")
			json.push(publish, item)
		end
	end
end

local plan = json.object()
json.set(plan, "base", base)
json.set(plan, "head", head)
json.set(plan, "publish", publish)
json.set(plan, "skipped", skipped)
pw.report.data(json.compact(plan))
