#!/usr/bin/env python3
"""Small dependency-free HTTP load generator for the radar baseline.

It keeps one HTTP connection per worker (keep-alive) and reports latency
percentiles and status counts. Use the same script for baseline and optimized
runs so the client-side overhead is comparable.
"""

import argparse
import http.client
import json
import threading
import time
import urllib.parse
from datetime import datetime


def percentile(sorted_values, p):
    if not sorted_values:
        return 0.0
    index = max(0, min(len(sorted_values) - 1, int(p * len(sorted_values) + 0.999999) - 1))
    return sorted_values[index]


def worker(url, concurrency_index, measure_start, end_time, timeout):
    parts = urllib.parse.urlsplit(url)
    host = parts.hostname
    port = parts.port or (443 if parts.scheme == "https" else 80)
    path = parts.path or "/"
    if parts.query:
        path += "?" + parts.query

    latencies = []
    statuses = {}
    errors = 0
    bytes_received = 0
    connection = None

    while True:
        now = time.perf_counter()
        if now >= end_time:
            break
        try:
            if connection is None:
                connection = http.client.HTTPConnection(host, port, timeout=timeout)
            started = time.perf_counter()
            connection.request("GET", path, headers={"Connection": "keep-alive", "Accept": "application/json"})
            response = connection.getresponse()
            body = response.read()
            elapsed_ms = (time.perf_counter() - started) * 1000.0
            if measure_start <= started < end_time:
                latencies.append(elapsed_ms)
                statuses[response.status] = statuses.get(response.status, 0) + 1
                bytes_received += len(body)
                if response.status >= 400:
                    errors += 1
        except Exception:
            if measure_start <= time.perf_counter() < end_time:
                errors += 1
            if connection is not None:
                try:
                    connection.close()
                except Exception:
                    pass
                connection = None
            time.sleep(0.01)

    if connection is not None:
        try:
            connection.close()
        except Exception:
            pass
    return latencies, statuses, errors, bytes_received


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", required=True)
    parser.add_argument("--concurrency", type=int, default=20)
    parser.add_argument("--duration", type=float, default=15.0)
    parser.add_argument("--warmup", type=float, default=0.0)
    parser.add_argument("--timeout", type=float, default=30.0)
    parser.add_argument("--output")
    args = parser.parse_args()
    if args.concurrency <= 0 or args.duration <= 0:
        raise SystemExit("concurrency and duration must be positive")

    started_at = datetime.now().isoformat(timespec="seconds")
    measure_start = time.perf_counter() + max(0.0, args.warmup)
    end_time = measure_start + args.duration
    threads = []
    results = [None] * args.concurrency

    def run(index):
        results[index] = worker(args.url, index, measure_start, end_time, args.timeout)

    for index in range(args.concurrency):
        thread = threading.Thread(target=run, args=(index,), daemon=True)
        thread.start()
        threads.append(thread)
    for thread in threads:
        thread.join()

    latencies = []
    statuses = {}
    errors = 0
    bytes_received = 0
    for result in results:
        if result is None:
            continue
        worker_latencies, worker_statuses, worker_errors, worker_bytes = result
        latencies.extend(worker_latencies)
        errors += worker_errors
        bytes_received += worker_bytes
        for status, count in worker_statuses.items():
            statuses[status] = statuses.get(status, 0) + count
    latencies.sort()
    requests = len(latencies)
    elapsed = max(0.001, end_time - measure_start)
    summary = {
        "startedAt": started_at,
        "url": args.url,
        "concurrency": args.concurrency,
        "warmupSeconds": args.warmup,
        "durationSeconds": args.duration,
        "requests": requests,
        "errors": errors,
        "rps": round(requests / elapsed, 2),
        "statuses": statuses,
        "bytesReceived": bytes_received,
        "latencyMs": {
            "avg": round(sum(latencies) / requests, 2) if requests else 0.0,
            "p50": round(percentile(latencies, 0.50), 2),
            "p95": round(percentile(latencies, 0.95), 2),
            "p99": round(percentile(latencies, 0.99), 2),
            "max": round(latencies[-1], 2) if latencies else 0.0,
        },
    }
    text = json.dumps(summary, ensure_ascii=False, indent=2)
    if args.output:
        with open(args.output, "w", encoding="utf-8") as handle:
            handle.write(text)
    print(text)


if __name__ == "__main__":
    main()
