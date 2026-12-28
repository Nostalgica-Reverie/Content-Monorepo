#!/usr/bin/env bash
# Builds every Rekindled Legacy pack: generate, copy the core pack in, refresh the locks
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 scripts/rekindled/generate.py
python3 scripts/rekindled/sync.py
for pack in modpacks/.bases/rekindled-common/1.21.1-neoforge modpacks/rekindled/1.21.1-neoforge-tu*; do
  (cd "$pack" && packwand refresh >/dev/null && echo "$(basename "$pack"): $(packwand lock check 2>&1 | tail -1)")
done
