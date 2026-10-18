--!pw caps=read:git,read:workspace,read:fs

local ci = require("@pw/ci")
local monorepo = require("@ws/monorepo")

local base, head = ...
assert(type(base) == "string" and base ~= "", "usage: run pre-push -- <base> [head]")
head = head or "HEAD"

local changes = ci.changes(base, head)
local changed_paths = {}
for _, path in ipairs(changes.paths) do
	changed_paths[path] = true
end

local errors, warnings, checked = 0, 0, 0
local function report(severity: "error" | "warning" | "info", code: string, path: string, message: string)
	if severity == "error" then
		errors += 1
	elseif severity == "warning" then
		warnings += 1
	end
	pw.report.finding({ severity = severity, code = code, path = path, message = message })
end

for directory, entry in pw.sorted(changes.projects) do
	checked += 1
	local project = entry.project
	local manifest = project.manifest
	local manifest_path = directory .. "/manifest.json"
	local changelog_path = directory .. "/changelog.md"

	-- What `validate` rejects in CI.
	if manifest.role == nil then
		report("error", "role-missing", manifest_path, 'no `role`; set "none" unless it is a base or a consumer')
	end
	local hand_written = monorepo.changelog_is_file(manifest)
	local changelog_ok = true
	if hand_written then
		changelog_ok = false
		if not pw.fs.exists(changelog_path) then
			report("error", "changelog-missing", changelog_path, "changelog.md is missing")
		elseif not monorepo.has_body(pw.fs.read(changelog_path)) then
			report("error", "changelog-empty", changelog_path, "changelog.md has only headings or blank lines")
		else
			changelog_ok = true
		end
	end
	for _, dir in ipairs(monorepo.expected_dirs(manifest)) do
		local path = directory .. "/" .. dir
		local bare = string.match(dir, "^(.+)%-[mc][rf]$")
		if not pw.fs.is_directory(path) and bare and pw.fs.is_directory(directory .. "/" .. bare) then
			report("error", "variant-dir-missing", manifest_path, `pwf:30 wants {dir}/ but the pack is in {bare}/; lifting to pwf:31 fixes it`)
		elseif not pw.fs.is_directory(path) then
			report("error", "variant-dir-missing", manifest_path, `a variant needs {dir}/, which does not exist`)
		elseif monorepo.is_pwf31(manifest) and not pw.fs.exists(path .. "/pw.lock") then
			report("error", "lock-missing", path, `{dir}/ has no pw.lock`)
		end
	end

	-- What publishes.
	if not monorepo.published(project) then
		report("info", "base-project", manifest_path, "a base project: never publishes; its consumers rebuild")
	elseif entry.reasons.changed then
		local bump = monorepo.bump(base, head, project)
		if bump == nil then
			report("warning", "no-version-bump", manifest_path, `changed, but version is still {manifest.version}: CI will not publish it`)
		else
			report("info", "publishes", manifest_path, `publishes {project.id} {bump.from or "(new)"} -> {bump.to}`)
			if hand_written and changelog_ok and not changed_paths[changelog_path] then
				report("warning", "changelog-untouched", changelog_path, "version bumped, but changelog.md did not change")
			end
		end
	else
		report("info", "base-changed", manifest_path, "rebuilds because its base changed; sync.yml brings the change in")
	end

	-- Packs nothing builds.
	for _, dir in ipairs(monorepo.unlisted_dirs(project)) do
		report("warning", "variant-dir-unlisted", directory .. "/" .. dir, `{dir}/ holds a pack, but no variant names it: never built or published`)
	end
end

if head ~= "HEAD" and head ~= pw.git.head() then
	pw.report.text(`note: files were read from the working tree, which is not {head}`)
end
pw.report.text(`pre-push: {checked} project(s), {errors} error(s), {warnings} warning(s) for {base}..{head}; CI's validate decides, this never blocks a push`)
