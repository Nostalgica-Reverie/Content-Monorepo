--!pw caps=read:git,read:workspace,read:fs

local json = require("@pw/json")
local monorepo = require("@ws/monorepo")

local found = json.array()
for _, project in ipairs(pw.workspace.projects()) do
	if monorepo.full_auto(project.manifest) then
		local item = json.object()
		json.set(item, "id", project.id)
		json.set(item, "directory", project.directory)
		json.push(found, item)
	end
end
pw.report.data(json.compact(found))
