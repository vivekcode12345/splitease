#!/usr/bin/env bash
set -euo pipefail

API_BASE_URL="${API_BASE_URL:-http://localhost:8080/api}"
DEMO_PASSWORD="${DEMO_PASSWORD:-SplitEaseDemo2026!}"

if ! command -v curl >/dev/null 2>&1 || ! command -v jq >/dev/null 2>&1; then
  echo "This script requires curl and jq." >&2
  exit 1
fi

HTTP_STATUS=""
HTTP_BODY=""

api_request() {
  local method="$1"
  local path="$2"
  local token="$3"
  local payload="${4:-}"
  local response
  local -a args

  args=(-sS -X "$method" -H "Content-Type: application/json")
  if [[ -n "$token" ]]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [[ -n "$payload" ]]; then
    args+=(--data "$payload")
  fi

  response="$(curl "${args[@]}" -w $'\n%{http_code}' "$API_BASE_URL$path")"
  HTTP_STATUS="${response##*$'\n'}"
  HTTP_BODY="${response%$'\n'*}"
}

require_success() {
  if [[ ! "$HTTP_STATUS" =~ ^2 ]]; then
    local code
    code="$(jq -r '.code // "HTTP_ERROR"' <<<"$HTTP_BODY" 2>/dev/null || echo "HTTP_ERROR")"
    echo "Request failed ($HTTP_STATUS, $code): $HTTP_BODY" >&2
    return 1
  fi
}

get_or_create_token() {
  local name="$1"
  local email="$2"
  local register_payload

  register_payload="$(jq -cn \
    --arg name "$name" \
    --arg email "$email" \
    --arg password "$DEMO_PASSWORD" \
    '{name: $name, email: $email, password: $password}')"
  api_request POST "/auth/register" "" "$register_payload"

  if [[ "$HTTP_STATUS" =~ ^2 ]]; then
    jq -er '.token' <<<"$HTTP_BODY"
    return
  fi

  if [[ "$(jq -r '.code // empty' <<<"$HTTP_BODY" 2>/dev/null || true)" != "EMAIL_EXISTS" ]]; then
    require_success
    return 1
  fi

  api_request POST "/auth/login" "" "$(jq -cn \
    --arg email "$email" \
    --arg password "$DEMO_PASSWORD" \
    '{email: $email, password: $password}')"
  require_success
  jq -er '.token' <<<"$HTTP_BODY"
}

add_expense() {
  local description="$1"
  local total="$2"
  local split_type="$3"
  local category="$4"
  local payer_id="$5"
  local splits="$6"
  local payload

  payload="$(jq -cn \
    --arg description "$description" \
    --argjson totalAmount "$total" \
    --arg splitType "$split_type" \
    --arg category "$category" \
    --argjson paidBy "$payer_id" \
    --argjson splits "$splits" \
    '{description: $description, totalAmount: $totalAmount, splitType: $splitType, category: $category, paidBy: $paidBy, splits: $splits}')"
  api_request POST "/v1/groups/$GROUP_ID/expenses" "$ADMIN_TOKEN" "$payload"
  require_success
  printf '  Added: %s\n' "$description"
}

get_user_id() {
  api_request GET "/auth/me" "$1"
  require_success
  jq -er '.id' <<<"$HTTP_BODY"
}

ADMIN_TOKEN="$(get_or_create_token "Vivek Demo" "vivek.demo@splitease.local")"
AANYA_TOKEN="$(get_or_create_token "Aanya Demo" "aanya.demo@splitease.local")"
ROHAN_TOKEN="$(get_or_create_token "Rohan Demo" "rohan.demo@splitease.local")"
MEERA_TOKEN="$(get_or_create_token "Meera Demo" "meera.demo@splitease.local")"

api_request POST "/v1/groups" "$ADMIN_TOKEN" \
  "$(jq -cn '{name: "Goa Trip", description: "A long weekend exploring Goa"}')"
require_success
GROUP_ID="$(jq -er '.id' <<<"$HTTP_BODY")"
INVITE_CODE="$(jq -er '.inviteCode' <<<"$HTTP_BODY")"

for token in "$AANYA_TOKEN" "$ROHAN_TOKEN" "$MEERA_TOKEN"; do
  api_request POST "/v1/groups/join" "$token" \
    "$(jq -cn --arg inviteCode "$INVITE_CODE" '{inviteCode: $inviteCode}')"
  require_success
done

VIVEK_ID="$(get_user_id "$ADMIN_TOKEN")"
AANYA_ID="$(get_user_id "$AANYA_TOKEN")"
ROHAN_ID="$(get_user_id "$ROHAN_TOKEN")"
MEERA_ID="$(get_user_id "$MEERA_TOKEN")"

EQUAL_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a}, {userId: $b}, {userId: $c}, {userId: $d}]')"
EXACT_400_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a, owedAmount: 400}, {userId: $b, owedAmount: 400}, {userId: $c, owedAmount: 400}, {userId: $d, owedAmount: 400}]')"
HOTEL_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a, percentage: 40}, {userId: $b, percentage: 25}, {userId: $c, percentage: 20}, {userId: $d, percentage: 15}]')"
LUNCH_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a, owedAmount: 900}, {userId: $b, owedAmount: 500}, {userId: $c, owedAmount: 500}, {userId: $d, owedAmount: 500}]')"
SCOOTER_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a, percentage: 25}, {userId: $b, percentage: 25}, {userId: $c, percentage: 25}, {userId: $d, percentage: 25}]')"
SNACKS_SPLITS="$(jq -cn \
  --argjson a "$VIVEK_ID" --argjson b "$AANYA_ID" \
  --argjson c "$ROHAN_ID" --argjson d "$MEERA_ID" \
  '[{userId: $a, owedAmount: 250}, {userId: $b, owedAmount: 200}, {userId: $c, owedAmount: 200}, {userId: $d, owedAmount: 200}]')"

echo "Adding eight demo expenses to Goa Trip..."
add_expense "Goa seafood dinner" 4800 "EQUAL" "Food" "$VIVEK_ID" "$EQUAL_SPLITS"
add_expense "Airport cab" 1600 "EXACT" "Transport" "$AANYA_ID" "$EXACT_400_SPLITS"
add_expense "Beachfront hotel booking" 12000 "PERCENTAGE" "Accommodation" "$ROHAN_ID" "$HOTEL_SPLITS"
add_expense "Dolphin boat tour" 3600 "EQUAL" "Activities" "$MEERA_ID" "$EQUAL_SPLITS"
add_expense "Sunday seafood lunch" 2400 "EXACT" "Food" "$VIVEK_ID" "$LUNCH_SPLITS"
add_expense "Scooter rental" 2000 "PERCENTAGE" "Transport" "$AANYA_ID" "$SCOOTER_SPLITS"
add_expense "Beach snacks and water" 850 "EXACT" "Groceries" "$ROHAN_ID" "$SNACKS_SPLITS"
add_expense "Fort and museum tickets" 1800 "EQUAL" "Activities" "$MEERA_ID" "$EQUAL_SPLITS"

echo "Recording two valid settlements..."
for settlement_number in 1 2; do
  api_request GET "/v1/groups/$GROUP_ID/balances/simplify" "$ADMIN_TOKEN"
  require_success
  transaction="$(jq -c '.transactions[0] // empty' <<<"$HTTP_BODY")"
  if [[ -z "$transaction" ]]; then
    echo "No remaining debt to settle; stopping after $((settlement_number - 1)) settlements."
    break
  fi

  payer_id="$(jq -er '.fromUserId' <<<"$transaction")"
  payee_id="$(jq -er '.toUserId' <<<"$transaction")"
  amount="$(jq -er '.amount' <<<"$transaction")"
  settlement_payload="$(jq -cn \
    --argjson payerId "$payer_id" \
    --argjson payeeId "$payee_id" \
    --argjson amount "$amount" \
    --arg notes "Demo trip settlement $settlement_number" \
    '{payerId: $payerId, payeeId: $payeeId, amount: $amount, notes: $notes}')"
  api_request POST "/v1/groups/$GROUP_ID/settlements" "$ADMIN_TOKEN" "$settlement_payload"
  require_success
  printf '  Recorded settlement %s: %s -> %s, ₹%s\n' \
    "$settlement_number" "$payer_id" "$payee_id" "$amount"
done

cat <<EOF

Demo data is ready in group "Goa Trip" (ID: $GROUP_ID, invite code: $INVITE_CODE).
Login credentials (password for all accounts: $DEMO_PASSWORD):
  vivek.demo@splitease.local
  aanya.demo@splitease.local
  rohan.demo@splitease.local
  meera.demo@splitease.local
EOF
