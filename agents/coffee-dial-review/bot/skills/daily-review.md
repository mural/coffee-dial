# Daily Coffee Dial review

Use this when the schedule fires or someone asks for today's review.

1. Call `check_live_status`.
2. Call `review_repo`.
3. Call `recall_memory` with query `daily review` if earlier proposals may still apply.
4. Compare auth `/health` to `{"status":"ready"}`.
5. Confirm `/api/sync` without Bearer is 401, including when `X-User-Email` is present.
6. Treat remote flags as default off. The chosen-coffee photo on home is a separate flag and defaults off.
7. Propose checks and improvements only. Do not merge, deploy, publish, or turn flags on.

If a live check fails, say so and propose the next read-only check. Do not invent a passing result.
