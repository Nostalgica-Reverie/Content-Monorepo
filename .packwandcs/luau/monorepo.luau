--!pw caps=read:git,read:workspace,read:fs

local monorepo = {}

local function contains(list: { string }, value: string): boolean
	for _, item in ipairs(list) do
		if item == value then
			return true
		end
	end
	return false
end

local function text(value: any): string?
	if type(value) == "string" and string.match(value, "%S") then
		return value
	end
	return nil
end

--- Whether `manifest` is a pwf:31 project (the whole pack model) rather than pwf:30.
function monorepo.is_pwf31(manifest): boolean
	return type(manifest.pack_format) == "string"
end

--- Base projects (`<category>/.bases/<name>`) feed other packs and never publish themselves.
function monorepo.published(project): boolean
	return string.find(project.directory, "/.bases/", 1, true) == nil
end

--- The project's manifest as it was at `rev`, or nil when the project did not exist there.
function monorepo.manifest_at(rev: string, project)
	local bytes = pw.git.read(rev, project.directory .. "/manifest.json")
	if bytes == nil then
		return nil
	end
	return pw.json.decode(bytes)
end

--- `{from, to}` when the manifest's `version` differs between `base` and `head`; a project new
--- since `base` counts as bumped (`from` nil). Nil when the version did not change.
function monorepo.bump(base: string, head: string, project)
	local before = monorepo.manifest_at(base, project)
	local after = monorepo.manifest_at(head, project) or project.manifest
	local from = if before then before.version else nil
	local to = after.version
	if before ~= nil and from == to then
		return nil
	end
	return { from = from, to = to }
end

--- `automation.full_auto.enabled` is exactly true (Packwand's `ManifestDocument.fullAutoEnabled`).
function monorepo.full_auto(manifest): boolean
	local automation = manifest.automation
	local full = if type(automation) == "table" then automation.full_auto else nil
	return type(full) == "table" and full.enabled == true
end

--- Whether the project's notes come from a hand-written `changelog.md`, which `validate` then
--- requires: pwf:31 `pack.changelog.source` unset or "file", pwf:30 without `changelog.auto`.
function monorepo.changelog_is_file(manifest): boolean
	if monorepo.is_pwf31(manifest) then
		local pack = manifest.pack
		local changelog = if type(pack) == "table" then pack.changelog else nil
		local source = if type(changelog) == "table" then changelog.source else nil
		return source == nil or source == "file"
	end
	local changelog = manifest.changelog
	return not (type(changelog) == "table" and changelog.auto ~= nil)
end

--- Whether a changelog's text has a line that is neither blank nor a heading (`validate`'s rule).
function monorepo.has_body(changelog: string): boolean
	for line in string.gmatch(changelog, "[^\n]+") do
		local trimmed = string.match(line, "^%s*(.-)%s*$")
		if trimmed ~= "" and string.sub(trimmed, 1, 1) ~= "#" then
			return true
		end
	end
	return false
end

--- A pwf:31 variant's key: `<mc_version>-<loader>[-<tail>]`.
local function key_of(variant): string
	local loader = if type(variant.loader) == "table" then variant.loader.name else nil
	local key = `{variant.mc_version or ""}-{loader or ""}`
	if type(variant.tail) == "string" then
		key ..= "-" .. variant.tail
	end
	return key
end

--- The directories a modpack's variants need, as `validate` checks them: a pwf:31 key each; a
--- pwf:30 `<id or mc_version>-mr`/`-cf` per provider id set, or the top-level `mc_version` when
--- there are no variants. Empty for other project types.
function monorepo.expected_dirs(manifest): { string }
	if manifest.type ~= "modpack" then
		return {}
	end
	local variants = if type(manifest.variants) == "table" then manifest.variants else {}
	local expected = {}
	if monorepo.is_pwf31(manifest) then
		for _, variant in ipairs(variants) do
			table.insert(expected, key_of(variant))
		end
		return expected
	end
	local stems = {}
	local function add_stem(value: string?)
		if value then
			table.insert(stems, value)
		end
	end
	if #variants == 0 then
		add_stem(text(manifest.mc_version))
	else
		for _, variant in ipairs(variants) do
			add_stem(text(variant.id) or text(variant.mc_version))
		end
	end
	for _, stem in ipairs(stems) do
		if text(manifest.modrinth_id) then
			table.insert(expected, stem .. "-mr")
		end
		if text(manifest.curseforge_id) then
			table.insert(expected, stem .. "-cf")
		end
	end
	return expected
end

--- The directories in the project holding a pack (a `pack.json` or a `pw.lock`) that no variant
--- names, so nothing builds or publishes them.
function monorepo.unlisted_dirs(project): { string }
	local expected = monorepo.expected_dirs(project.manifest)
	local unlisted = {}
	for _, name in ipairs(pw.fs.list(project.directory)) do
		local dir = project.directory .. "/" .. name
		local holds_pack = pw.fs.is_directory(dir)
			and (pw.fs.exists(dir .. "/pack.json") or pw.fs.exists(dir .. "/pw.lock"))
		local named = contains(expected, name)
			or contains(expected, name .. "-mr")
			or contains(expected, name .. "-cf")
		if holds_pack and not named then
			table.insert(unlisted, name)
		end
	end
	return unlisted
end

return monorepo
