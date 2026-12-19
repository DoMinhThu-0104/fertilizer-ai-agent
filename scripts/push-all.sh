#!/usr/bin/env bash
# Đẩy tất cả nhánh feature trong scripts/branches.txt lên origin. Mỗi người chỉ cần đẩy nhánh của vai mình: ROLE=A ./scripts/push-all.sh
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"; ROLE="${ROLE:-}"
grep -v '^#' "$DIR/branches.txt" | grep -v '^$' | while IFS='|' read -r branch role _; do
  [ -n "$ROLE" ] && [ "$ROLE" != "$role" ] && continue
  git push -u origin "$branch"
done
