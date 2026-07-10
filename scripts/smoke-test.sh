#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
EMAIL="smoke-$(date +%s)@seatsure.test"
PASSWORD="Smoke-pass-123"

for port in 8080 8081 8082 8083 8084 8085; do
  curl --fail --silent --show-error "http://localhost:${port}/actuator/health" >/dev/null
done

curl --fail --silent --show-error -X POST "${BASE_URL}/auth/register" \
  -H 'Content-Type: application/json' \
  -d "{\"name\":\"Smoke User\",\"email\":\"${EMAIL}\",\"password\":\"${PASSWORD}\"}" >/dev/null

LOGIN="$(curl --fail --silent --show-error -X POST "${BASE_URL}/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"email\":\"${EMAIL}\",\"password\":\"${PASSWORD}\"}")"
TOKEN="$(printf '%s' "$LOGIN" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
test -n "$TOKEN"

curl --fail --silent --show-error "${BASE_URL}/movies" >/dev/null
curl --fail --silent --show-error "${BASE_URL}/shows/1/seats" >/dev/null

HOLD="$(curl --fail --silent --show-error -X POST "${BASE_URL}/bookings/hold" \
  -H 'Content-Type: application/json' -H "Authorization: Bearer ${TOKEN}" \
  -d '{"showId":1,"seatIds":[1]}')"
HOLD_ID="$(printf '%s' "$HOLD" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')"
test -n "$HOLD_ID"

BOOKING="$(curl --fail --silent --show-error -X POST "${BASE_URL}/bookings/confirm" \
  -H 'Content-Type: application/json' -H "Authorization: Bearer ${TOKEN}" \
  -H "Idempotency-Key: smoke-${EMAIL}" \
  -d "{\"showId\":1,\"holdIds\":[${HOLD_ID}],\"totalAmount\":250.00}")"
BOOKING_ID="$(printf '%s' "$BOOKING" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')"
test -n "$BOOKING_ID"

curl --fail --silent --show-error "${BASE_URL}/bookings/${BOOKING_ID}" \
  -H "Authorization: Bearer ${TOKEN}" >/dev/null

echo "SeatSure smoke test passed: booking ${BOOKING_ID}"
