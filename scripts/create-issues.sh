#!/usr/bin/env bash
# Tạo một issue cho mỗi nhánh trong scripts/branches.txt. Cần gh đã đăng nhập (quyền Issues).
# Gán người: GH_A=tên-gh-của-Thư GH_B=... GH_C=... (không đặt thì không gán).
set -euo pipefail
REPO="${REPO:-DoMinhThu-0104/fertilizer-ai-agent}"; DIR="$(cd "$(dirname "$0")" && pwd)"; MAP="$DIR/.issue-map"; : > "$MAP"
for l in A B C; do v="GH_$l"; eval "assn_$l=\"\${$v:-}\""; done
grep -v '^#' "$DIR/branches.txt" | grep -v '^$' | while IFS='|' read -r branch role labels title body; do
  a="assn_$role"; as="${!a}"
  args=(--title "$title" --body "$body"$'\n\n'"Nhánh: \`$branch\` (vai $role). Gộp vào \`develop\` theo thứ tự trong scripts/branches.txt.")
  [ -n "$as" ] && args+=(--assignee "$as")
  url=$(gh issue create -R "$REPO" "${args[@]}" ${labels:+--label "$labels"} 2>/dev/null || gh issue create -R "$REPO" "${args[@]}")
  echo "$branch=${url##*/}" | tee -a "$MAP"
done
