# Benchmarks

Reproducible local scripts for a few synthetic workload mixes. Results are not throughput claims and not production SLOs.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## Safety gates

- Targets must be `http://127.0.0.1:<port>` or `http://localhost:<port>`.
- The runner refuses any other host.
- Default caps: 20 requests/second, 15 seconds measured duration, 3 seconds warmup, 2 seconds cooldown, concurrency 4.
- A run starts only when `BENCHMARK_OWNER_APPROVED=yes` is set. The 2026-12-29 audit did **not** set that flag.

## Workloads

| Name | Default endpoint | Mix |
| --- | --- | --- |
| `url` | `http://127.0.0.1:8080` | create + redirect |
| `ratelimiter` | `http://127.0.0.1:8081` | admission decisions |
| `bookings` | `http://127.0.0.1:8082` | list slots |
| `ingestion` | `http://127.0.0.1:8095` | accept synthetic events |

Credentials are the synthetic values from each module `.env.example`. Pass them through the environment. Do not put real secrets in the scripts.

## Run

Start the chosen module on loopback first. Then:

```bash
export BENCHMARK_OWNER_APPROVED=yes
python3 benchmarks/run.py --workload url --base-url http://127.0.0.1:8080
```

The script prints sample size, client setup, p50/p95/p99, error rate, and observed throughput for that local process only. Empty result tables stay empty until a real run fills them.

## Hypothetical targets

These numbers are study targets, not measurements:

| Workload | Hypothetical local p95 | Hypothetical error budget |
| --- | --- | --- |
| URL redirect | 50 ms | 1% |
| Rate-limit decision | 20 ms | 1% |
| Slot list | 50 ms | 1% |
| Event accept | 80 ms | 1% |

## Status

- Scripts: present
- Measured runs on 2026-12-29: **NOT RUN** because owner approval for a resource-intensive run was not given
