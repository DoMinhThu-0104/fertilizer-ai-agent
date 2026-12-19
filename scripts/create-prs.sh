#!/usr/bin/env bash
# Mở Pull Request vào develop cho các nhánh đã đẩy. Chạy create-issues.sh trước để PR tự ghi "Closes #n".
set -euo pipefail
REPO="${REPO:-DoMinhThu-0104/fertilizer-ai-agent}"; DIR="$(cd "$(dirname "$0")" && pwd)"; ROLE="${ROLE:-}"
grep -v '^#' "$DIR/branches.txt" | grep -v '^$' | while IFS='|' read -r branch role labels title body; do
  [ -n "$ROLE" ] && [ "$ROLE" != "$role" ] && continue
  n=$(grep "^$branch=" "$DIR/.issue-map" 2>/dev/null | cut -d= -f2 || true)
  gh pr create -R "$REPO" --base develop --head "$branch" --title "$title" \
    --body "${body}"$'\n\n'"${n:+Closes #$n}"$'\n\n'"Cần người còn lại duyệt trước khi gộp (vòng duyệt A→B→C→A)."
done
