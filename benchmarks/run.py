#!/usr/bin/env python3
"""Conservative local benchmark runner. Not a throughput claim."""

from __future__ import annotations

import argparse
import base64
import json
import os
import statistics
import sys
import threading
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timezone
from urllib.parse import urlparse

ALLOW_HOSTS = {"127.0.0.1", "localhost"}
MAX_RPS = 20
MAX_DURATION = 15
MAX_CONCURRENCY = 4


def require_local(url: str) -> None:
    parsed = urlparse(url)
    if parsed.scheme != "http" or parsed.hostname not in ALLOW_HOSTS:
        raise SystemExit(f"refusing non-local endpoint: {url}")


def basic(user: str, password: str) -> str:
    token = base64.b64encode(f"{user}:{password}".encode()).decode()
    return f"Basic {token}"


def request(method: str, url: str, headers: dict[str, str], body: bytes | None) -> tuple[int, float]:
    req = urllib.request.Request(url, data=body, method=method)
    for key, value in headers.items():
        req.add_header(key, value)
    started = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=5) as response:
            response.read()
            return response.status, (time.perf_counter() - started) * 1000
    except urllib.error.HTTPError as error:
        error.read()
        return error.code, (time.perf_counter() - started) * 1000
    except Exception:
        return 0, (time.perf_counter() - started) * 1000


def percentile(values: list[float], pct: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    index = min(len(ordered) - 1, max(0, int(round((pct / 100) * (len(ordered) - 1)))))
    return ordered[index]


def workload_call(name: str, base: str) -> tuple[int, float]:
    if name == "url":
        user = os.environ.get("URL_SHORTENER_OWNER_A", "owner-a")
        password = os.environ.get("URL_SHORTENER_OWNER_A_PASSWORD", "replace-local-owner-a")
        alias = "b" + uuid.uuid4().hex[:10]
        status, latency = request(
            "POST",
            f"{base}/api/v1/links",
            {
                "Authorization": basic(user, password),
                "Content-Type": "application/json",
                "Idempotency-Key": f"bench-{alias}",
            },
            json.dumps({"destination": "https://example.com/bench", "alias": alias}).encode(),
        )
        if status == 201:
            return request("GET", f"{base}/r/{alias}", {}, None)
        return status, latency
    if name == "ratelimiter":
        user = os.environ.get("RATE_LIMITER_CLIENT_A", "client-a")
        password = os.environ.get("RATE_LIMITER_CLIENT_A_PASSWORD", "replace-local-client-a")
        return request(
            "POST",
            f"{base}/api/v1/admissions",
            {"Authorization": basic(user, password), "Content-Type": "application/json"},
            b'{"policy":"demo","cost":1}',
        )
    if name == "bookings":
        user = os.environ.get("RESERVATION_CLIENT_A", "client-a")
        password = os.environ.get("RESERVATION_CLIENT_A_PASSWORD", "replace-local-client-a")
        return request("GET", f"{base}/api/v1/slots", {"Authorization": basic(user, password)}, None)
    if name == "ingestion":
        password = os.environ.get("ANALYTICS_PRODUCER_NORTH_PASSWORD", "replace-local-producer-north")
        occurred = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
        payload = {
            "eventId": str(uuid.uuid4()),
            "eventType": "CLICK",
            "occurredAt": occurred,
        }
        return request(
            "POST",
            f"{base}/api/v1/events",
            {
                "Authorization": basic("producer-north", password),
                "Content-Type": "application/json",
            },
            json.dumps(payload).encode(),
        )
    raise SystemExit(f"unknown workload: {name}")


def run_phase(name: str, base: str, duration: int, rps: int, concurrency: int) -> list[tuple[int, float]]:
    results: list[tuple[int, float]] = []
    lock = threading.Lock()
    stop_at = time.time() + duration
    interval = 1.0 / rps

    def worker() -> None:
        while time.time() < stop_at:
            item = workload_call(name, base)
            with lock:
                results.append(item)
            time.sleep(interval * concurrency)

    threads = [threading.Thread(target=worker) for _ in range(concurrency)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    return results


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--workload", required=True, choices=["url", "ratelimiter", "bookings", "ingestion"])
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--rps", type=int, default=10)
    parser.add_argument("--duration", type=int, default=10)
    parser.add_argument("--warmup", type=int, default=3)
    parser.add_argument("--cooldown", type=int, default=2)
    parser.add_argument("--concurrency", type=int, default=2)
    args = parser.parse_args()

    if os.environ.get("BENCHMARK_OWNER_APPROVED") != "yes":
        print("NOT RUN: set BENCHMARK_OWNER_APPROVED=yes after the owner approves a local run")
        return 2
    require_local(args.base_url)
    if not (1 <= args.rps <= MAX_RPS and 1 <= args.duration <= MAX_DURATION and 1 <= args.concurrency <= MAX_CONCURRENCY):
        raise SystemExit("requested rate, duration, or concurrency exceeds the conservative caps")

    print(f"warmup {args.warmup}s")
    run_phase(args.workload, args.base_url.rstrip("/"), args.warmup, args.rps, args.concurrency)
    print(f"measure {args.duration}s")
    measured = run_phase(args.workload, args.base_url.rstrip("/"), args.duration, args.rps, args.concurrency)
    print(f"cooldown {args.cooldown}s")
    time.sleep(args.cooldown)

    latencies = [item[1] for item in measured]
    errors = [item for item in measured if item[0] < 200 or item[0] >= 400]
    print(json.dumps({
        "status": "LOCAL RUN",
        "workload": args.workload,
        "baseUrl": args.base_url,
        "samples": len(measured),
        "concurrency": args.concurrency,
        "rpsCap": args.rps,
        "durationSeconds": args.duration,
        "p50Ms": round(percentile(latencies, 50), 2),
        "p95Ms": round(percentile(latencies, 95), 2),
        "p99Ms": round(percentile(latencies, 99), 2),
        "errorRate": round((len(errors) / len(measured)) if measured else 0, 4),
        "observedRps": round((len(measured) / args.duration) if args.duration else 0, 2),
        "note": "Local educational measurement only. Not a production SLO.",
    }, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
