# Baseline benchmark scripts

These scripts are for the isolated `internship_radar_bench` database and the
`radar-bench` RabbitMQ vhost. The bench profile also uses Redis database 5.
Do not run them against production data.

- `seed-baseline.sql`: 10,000 jobs, 1,000 subscribers, 1,000 filter rules plus
  one catch-all rule (id=1001).
- `http_load.py`: dependency-free keep-alive HTTP load generator that reports
  QPS and latency percentiles.
- `mock_webhook.py`: local receiver; paths beginning with `/fail` return 500.
- `seed-duplicate-jobs.sql`: 400 duplicate `JOB_CHANGED` outbox messages for
  200 unique jobs (2 per job); catch-all candidates should be 200.
- `seed-duplicate-notify.sql`: 50 duplicate `NOTIFY_DISPATCH` messages for one
  Webhook delivery; expects `mock_webhook.py` on port 19101 and an empty
  delivery created by this script.
- Optimized benches additionally apply `sql/003_job_keyset_index.sql` after
  the schema and seed; the optimized application expects `job_posting.sort_time`
  and the keyset indexes.

The measured reports are documented in
[`docs/baseline/BASELINE_REPORT.md`](../../docs/baseline/BASELINE_REPORT.md) and
[`docs/optimized/OPTIMIZATION_REPORT.md`](../../docs/optimized/OPTIMIZATION_REPORT.md).
