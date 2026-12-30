---
cron: "0 12 * * *"
---

Run the daily Coffee Dial review. Follow the daily-review skill.
Call `check_live_status` and `review_repo`.
Propose checks and improvements only.
Do not merge, deploy, publish, or turn any remote flag on.
