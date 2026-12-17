#!/usr/bin/env bash
# Kiểm thử đường vào webhook KHÔNG cần Meta: gửi tin có chữ ký HMAC-SHA256 giống Meta.
# Dùng: FB_APP_SECRET=... ./scripts/e2e-webhook.sh http://localhost:8080 "Giá NPK bao nhiêu?"
set -euo pipefail
BASE="${1:-http://localhost:8080}"; TEXT="${2:-Xin chào}"; : "${FB_APP_SECRET:?đặt FB_APP_SECRET}"
MID="m_test_$(date +%s%N)"; PAGE="${PAGE_ID:-TEST_PAGE}"; USER_ID="${SENDER_ID:-TEST_USER_1}"
BODY=$(printf '{"object":"page","entry":[{"id":"%s","time":1,"messaging":[{"sender":{"id":"%s"},"recipient":{"id":"%s"},"timestamp":1,"message":{"mid":"%s","text":"%s"}}]}]}' "$PAGE" "$USER_ID" "$PAGE" "$MID" "$TEXT")
SIG="sha256=$(printf '%s' "$BODY" | openssl dgst -sha256 -hmac "$FB_APP_SECRET" -hex | sed 's/^.* //')"
echo "→ gửi hợp lệ:"; curl -s -o /dev/null -w "%{http_code}\n" -X POST "$BASE/webhooks/facebook" -H "Content-Type: application/json" -H "X-Hub-Signature-256: $SIG" -d "$BODY"
echo "→ gửi lại cùng mid (phải vẫn 200, không tạo tin thứ hai):"; curl -s -o /dev/null -w "%{http_code}\n" -X POST "$BASE/webhooks/facebook" -H "Content-Type: application/json" -H "X-Hub-Signature-256: $SIG" -d "$BODY"
echo "→ chữ ký sai (phải 403/401):"; curl -s -o /dev/null -w "%{http_code}\n" -X POST "$BASE/webhooks/facebook" -H "Content-Type: application/json" -H "X-Hub-Signature-256: sha256=00" -d "$BODY"
echo "Kiểm tra tiếp bằng SQL: SELECT direction, reply_status, left(body,60) FROM message ORDER BY id DESC LIMIT 5;"
