--!pw caps=read:fs

local json = require("@pw/json")

local TARGETS = "build-targets.json"

local plan = json.object()
local mrpacks = json.array()
local built = pw.fs.exists(TARGETS)
if built then
	for _, target in ipairs(pw.json.decode(pw.fs.read(TARGETS))) do
		if target.projectType == "modpack" and type(target.artifacts) == "table" then
			for _, artifact in ipairs(target.artifacts) do
				if artifact.platform == "modrinth" and artifact.exists == true then
					json.push(mrpacks, artifact.path)
				end
			end
		end
	end
end
json.set(plan, "built", built)
json.set(plan, "mrpacks", mrpacks)
pw.report.data(json.compact(plan))
