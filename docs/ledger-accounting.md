# Ledger accounting

Every money movement is a **journal** (`ledger_transactions`) of at least two **entries**
(`ledger_entries`). Debits always equal credits. Journals are never edited or deleted: a correction is a
new journal (a reversal) that points at the original through `reverses_id`.

## Accounts

| Account | Owner | May go negative | Meaning |
| --- | --- | --- | --- |
| `SIMULATED_INCOME_CLEARING` | system | yes | Where simulated salaries come from |
| `EXTERNAL_DESTINATION_CLEARING` | system | yes | Money that has left PaySplit |
| `SPENDABLE` | user | no | What the user can spend |
| `RESERVED` | user | no | Held for payments that are not final yet |
| `PORTFOLIO` | portfolio | no | A named pot inside PaySplit |

Each account stores `balance = credits - debits`, updated only while the row is locked. A `CHECK`
constraint makes it impossible for a user account to go negative, even if application code were wrong.
Across the whole ledger the balances sum to zero.

## Journals

| Event | Debit | Credit | Source key |
| --- | --- | --- | --- |
| Income verified | Income clearing | User spendable | `INCOME:<incomeId>` |
| Reserve for external payment | User spendable | User reserved | `PAYMENT_RESERVE:<paymentId>:<generation>` |
| Portfolio allocation | User spendable | Portfolio | `PORTFOLIO_ALLOCATION:<allocationId>` |
| Payment confirmed successful | User reserved | External clearing | `PAYMENT_SETTLED:<paymentId>` |
| Payment failed or cancelled | User reserved | User spendable | `PAYMENT_RELEASED:<paymentId>:<generation>` |
| Successful payment reversed | External clearing | User spendable | `PAYMENT_REVERSED:<paymentId>` |

The **source key is unique**. Posting the same event twice inserts nothing, so every caller is safe to retry.

## What the client shows

`GET /api/v1/balances`:

- `totalIncome`: sum of income journals;
- `totalSpendable`: the spendable balance;
- `totalAllocated` = `totalIncome - totalSpendable`, which is reserved + in portfolios + paid out;
- `reserved`, `inPortfolios`, `paidOut`: the breakdown.

## Guarantees and how they are enforced

| Guarantee | Enforcement |
| --- | --- |
| Debits = credits per journal | Service check, plus a deferred constraint trigger at commit |
| Positive amounts, max 2 decimals | Service check and `CHECK (amount > 0)` |
| No double posting | Unique `source_key` with `ON CONFLICT DO NOTHING` |
| Immutability | Triggers reject UPDATE and DELETE on journals and entries |
| Spendable never negative | Row lock, service check, and a `CHECK` constraint |
| No deadlocks between postings | Accounts locked in ascending id order |
| No settlement before confirmation | Settlement is posted only by the confirmed-success path |
| Whole ledger balances | `GET /api/v1/admin/ledger/trial-balance`, plus a daily check recorded in the audit log |
