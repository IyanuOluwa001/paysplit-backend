# API examples (curl)

```bash
BASE=http://localhost:8080/api/v1      # or https://<service>.onrender.com/api/v1
```

Money is sent and returned as strings. Errors are Problem Details:
`{"status":422,"code":"PERCENTAGE_TOTAL_EXCEEDED","detail":"...","correlationId":"..."}`.

## Auth

```bash
curl -s -X POST $BASE/auth/register -H 'Content-Type: application/json' \
  -d '{"firstName":"Ada","lastName":"Obi","email":"ada@example.com","password":"Password123"}'
# -> 201 {"id":"...","verificationStatus":"PENDING","virtualAccountNumber":"90xxxxxxxx",...}

ADMIN=$(curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"<ADMIN_PASSWORD>"}' | jq -r .accessToken)

curl -s -X PATCH $BASE/admin/users/<userId>/verification -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d '{"status":"VERIFIED"}'

LOGIN=$(curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","password":"Password123"}')
TOKEN=$(echo $LOGIN | jq -r .accessToken); REFRESH=$(echo $LOGIN | jq -r .refreshToken)

curl -s $BASE/users/me -H "Authorization: Bearer $TOKEN"
curl -s -X POST $BASE/auth/refresh -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$REFRESH\"}"
curl -s -X POST $BASE/auth/logout  -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$REFRESH\"}"   # 204
```

## Portfolios and destinations

```bash
POT=$(curl -s -X POST $BASE/portfolios -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $(uuidgen)" -d '{"name":"Savings pot"}' | jq -r .id)

curl -s -X POST $BASE/destinations -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d "{\"type\":\"Savings\",\"valueType\":\"FIXED\",\"value\":\"200000\",\"target\":{\"kind\":\"PAYSPLIT_PORTFOLIO\",\"portfolioId\":\"$POT\"}}"

curl -s -X POST $BASE/destinations -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"Mother","valueType":"FIXED","value":"100000","target":{"kind":"EXTERNAL_ACCOUNT","institutionCode":"058","accountNumber":"0123456789","accountName":"Mrs Obi"}}'

curl -s -X POST $BASE/destinations -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"Brother","valueType":"FIXED","value":"50000","target":{"kind":"EXTERNAL_ACCOUNT","institutionCode":"058","accountNumber":"0123456788"}}'

curl -s -X POST $BASE/destinations -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"Investments","valueType":"PERCENTAGE","value":"10","target":{"kind":"EXTERNAL_ACCOUNT","institutionCode":"044","accountNumber":"0123456787"}}'

curl -s "$BASE/destinations?status=ACTIVE" -H "Authorization: Bearer $TOKEN"
curl -s -X PATCH $BASE/destinations/<id> -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"valueType":"FIXED","value":"80000"}'
curl -s -X POST $BASE/destinations/<id>/deactivate -H "Authorization: Bearer $TOKEN"
curl -s -X POST $BASE/destinations/preview -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"salary":"600000"}'
```

## Simulated salary (admin or system, sandbox enabled)

```bash
curl -s -X POST $BASE/sandbox/income-events -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"virtualAccountNumber":"90xxxxxxxx","amount":"600000","currency":"NGN","source":"SIMULATED_EMPLOYER","externalReference":"PAYROLL-2026-12-0001"}'
# -> 202 {"duplicate":false,"incomeEvent":{"status":"ALLOCATED","executionId":"..."}}
# same request again -> 200 {"duplicate":true,...}
```

## Executions, balances, history

```bash
curl -s $BASE/executions/<executionId> -H "Authorization: Bearer $TOKEN"     # allocations + frozen rule snapshots
curl -s $BASE/balances -H "Authorization: Bearer $TOKEN"
# {"totalIncome":"600000.00","totalAllocated":"410000.00","totalSpendable":"190000.00","reserved":"210000.00",...}
curl -s "$BASE/transactions?page=0&size=20" -H "Authorization: Bearer $TOKEN"
curl -s $BASE/ledger/accounts -H "Authorization: Bearer $TOKEN"
curl -s $BASE/income-events -H "Authorization: Bearer $TOKEN"
curl -s -X POST $BASE/income-events/<id>/allocate -H "Authorization: Bearer $TOKEN"   # after ALLOCATION_BLOCKED
```

## Payments

```bash
curl -s -X POST $BASE/admin/worker/run -H "Authorization: Bearer $ADMIN"      # optional; the worker also polls
curl -s $BASE/payments -H "Authorization: Bearer $TOKEN"
curl -s $BASE/payments/<id>/attempts -H "Authorization: Bearer $TOKEN"
curl -s -X POST $BASE/payments/<id>/retry -H "Authorization: Bearer $TOKEN"   # only for FAILED

# simulator plays the bank
curl -s -X POST "$BASE/sandbox/provider/payments/<id>/webhook?type=PAYMENT_SUCCEEDED&times=2" -H "Authorization: Bearer $ADMIN"
curl -s -X POST $BASE/sandbox/provider/payments/<id>/reverse -H "Authorization: Bearer $ADMIN"
```

## Provider webhook (signed)

```bash
BODY='{"eventId":"evt-1","type":"PAYMENT_SUCCEEDED","reference":"PSP-<paymentId>-1"}'
TS=$(date +%s)
SIG="sha256=$(printf '%s.%s' "$TS" "$BODY" | openssl dgst -sha256 -hmac "$WEBHOOK_SECRET" -hex | sed 's/^.* //')"
curl -s -X POST $BASE/webhooks/provider -H 'Content-Type: application/json' \
  -H "X-PaySplit-Timestamp: $TS" -H "X-PaySplit-Signature: $SIG" -d "$BODY"
```

## Admin

```bash
curl -s "$BASE/admin/jobs?status=DEAD" -H "Authorization: Bearer $ADMIN"
curl -s $BASE/admin/payments/manual-review -H "Authorization: Bearer $ADMIN"
curl -s $BASE/admin/ledger/trial-balance -H "Authorization: Bearer $ADMIN"
curl -s -X POST $BASE/admin/reconciliation/run -H "Authorization: Bearer $ADMIN"
curl -s $BASE/admin/audit-logs -H "Authorization: Bearer $ADMIN"
```
