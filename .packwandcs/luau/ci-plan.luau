--!pw caps=read:git,read:workspace,read:fs
local base, head = ...
assert(type(base) == "string" and base ~= "", "usage: run ci-plan -- <base> [head]")
pw.report.data(require("@pw/ci").plan(base, head or "HEAD"))
