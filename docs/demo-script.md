# Demo script (3 to 5 minutes)

Before recording, open `https://<service>.onrender.com/actuator/health` once to wake the free instance.
Use Swagger UI or the Postman collection. Set `{{baseUrl}}`, log in as the admin, and keep both tokens.

1. **Register and log in (30 s).** Register Ada. Show `verificationStatus: PENDING` and her virtual
   account number. As admin, verify her. Log in as Ada.
2. **Create destinations (45 s).** Create a portfolio "Savings pot". Then create four destinations:
   - Savings: FIXED 200000, target the portfolio;
   - Mother: FIXED 100000, account `0123456789`;
   - Brother: FIXED 50000, account `0000000002` (this one will fail);
   - Investments: PERCENTAGE 10, account `0000000004` (pending, then success).

   Show the masked account numbers. Run the preview with 600000.
3. **Submit the salary (45 s).** As admin, `POST /sandbox/income-events` with 600000. Show the 202,
   then the execution: 410,000 allocated, 190,000 spendable, four allocations. Show `GET /balances`.
4. **Payments settle (45 s).** Call `POST /admin/worker/run` (or wait a few seconds). Mother is
   SUCCESSFUL, Brother FAILED with its funds back in spendable, Investments PENDING. Run the worker
   again after 30 s: Investments is SUCCESSFUL. The execution is PARTIALLY_COMPLETED. Retry Brother
   with `POST /payments/{id}/retry`. It gets a new reference (generation 2) and fails again, because the
   execution's frozen snapshot still points at the closed account. The funds are released again.
5. **Ledger and audit (30 s).** `GET /transactions` shows each journal with balanced entries. Show
   `GET /admin/ledger/trial-balance` with `balanced: true`, then `GET /audit-logs`.
6. **Idempotency (20 s).** Resubmit the same salary reference: `duplicate: true`, nothing changes.
7. **Over-allocation (30 s).** Submit 300000 with a new reference: `ALLOCATION_BLOCKED`, everything
   spendable. Lower a destination, then `POST /income-events/{id}/allocate`: ALLOCATED.
8. **Optional:** a payment to `0000000008`, then `POST /sandbox/provider/payments/{id}/reverse`. The
   payment becomes REVERSED and the money returns to spendable.
