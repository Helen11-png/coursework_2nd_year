#!/usr/bin/env python3
"""Нагрузочный прогон API MailForge для NFR-04 (p95 <= 2 с на пилотном наборе).

Скрипт использует только стандартную библиотеку Python 3 (без pip):
подходит для машины, где нет k6/JMeter, но есть Python.

Что делает:
  1. входит в API (POST /api/auth/login) и запоминает сессионную cookie;
  2. делает прогревочные запросы (не входят в статистику);
  3. выполняет N запросов в C потоков по списку эндпоинтов;
  4. считает min / среднее / p50 / p90 / p95 / p99 / max по времени ответа;
  5. пишет построчный CSV для протокола и завершает работу кодом 0,
     если p95 <= порога и не было HTTP-ошибок, иначе кодом 1.

Пример (данные уже загружены docs/tests/sql/seed-1000-clients.sql):
    python docs/tests/tools/load_test.py \
        --base-url http://localhost:8080 \
        --email admin@mailforge.local --password 'ПАРОЛЬ_ИЗ_infra/.env' \
        --requests 1000 --concurrency 10 \
        --csv docs/tests/load-test-2027-04-15.csv

По умолчанию читаются списковые эндпоинты, которые отдают реальные
данные пилота: KPI, сводка отчётов, кампании, клиенты, журнал доставки.
"""

import argparse
import csv
import json
import math
import sys
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from http.cookiejar import CookieJar
from pathlib import Path

DEFAULT_ENDPOINTS = (
    "/api/kpi",
    "/api/reports/summary",
    "/api/campaigns",
    "/api/clients?page=0&size=50",
    "/api/delivery-log?page=0&size=50",
)

LOGIN_PATH = "/api/auth/login"


def login(base_url, email, password, timeout):
    """Возвращает строку Cookie для последующих запросов."""
    jar = CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    body = json.dumps({"email": email, "password": password}).encode("utf-8")
    request = urllib.request.Request(base_url + LOGIN_PATH, data=body, method="POST")
    request.add_header("Content-Type", "application/json")
    try:
        with opener.open(request, timeout=timeout) as response:
            response.read()
            if response.status != 200:
                raise SystemExit(f"вход не удался: HTTP {response.status}")
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", "replace")[:300]
        raise SystemExit(f"вход не удался: HTTP {error.code} {detail}")
    except (urllib.error.URLError, TimeoutError, OSError) as error:
        raise SystemExit(f"сервер недоступен по адресу {base_url}: {error}")

    cookies = "; ".join(f"{c.name}={c.value}" for c in jar)
    if not cookies:
        raise SystemExit("вход прошёл, но сервер не выдал сессионную cookie")
    return cookies


def timed_get(url, cookie, timeout):
    """Один GET. Возвращает (код ответа, миллисекунды)."""
    request = urllib.request.Request(url, method="GET")
    request.add_header("Cookie", cookie)
    started = time.perf_counter()
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            response.read()
            code = response.status
    except urllib.error.HTTPError as error:
        error.read()
        code = error.code
    except (urllib.error.URLError, TimeoutError, OSError) as error:
        return 0, (time.perf_counter() - started) * 1000.0
    return code, (time.perf_counter() - started) * 1000.0


def percentile(values, p):
    """p-й процентиль (p в процентах) по ближайшему рангу."""
    if not values:
        return 0.0
    ordered = sorted(values)
    index = max(0, min(len(ordered) - 1, math.ceil(p / 100.0 * len(ordered)) - 1))
    return ordered[index]


def main():
    parser = argparse.ArgumentParser(description="Нагрузочный прогон API MailForge (NFR-04)")
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--email", required=True, help="логин пользователя с доступом к API")
    parser.add_argument("--password", required=True)
    parser.add_argument("--requests", type=int, default=1000, help="число замеряемых запросов")
    parser.add_argument("--concurrency", type=int, default=10, help="число параллельных потоков")
    parser.add_argument("--warmup", type=int, default=20, help="прогревочные запросы, не входят в статистику")
    parser.add_argument("--threshold-ms", type=float, default=2000.0, help="порог p95, мс (NFR-04 = 2000)")
    parser.add_argument("--timeout", type=float, default=30.0, help="таймаут одного запроса, с")
    parser.add_argument("--endpoints", default=",".join(DEFAULT_ENDPOINTS),
                        help="список путей через запятую")
    parser.add_argument("--csv", default="", help="куда сохранить построчный CSV")
    args = parser.parse_args()

    endpoints = [path.strip() for path in args.endpoints.split(",") if path.strip()]
    if not endpoints:
        raise SystemExit("пустой список эндпоинтов")

    cookie = login(args.base_url, args.email, args.password, args.timeout)

    for index in range(args.warmup):
        timed_get(args.base_url + endpoints[index % len(endpoints)], cookie, args.timeout)

    lock = threading.Lock()
    rows = []
    started = time.time()

    def worker(worker_index):
        local_rows = []
        for number in range(worker_index, args.requests, args.concurrency):
            path = endpoints[number % len(endpoints)]
            code, elapsed = timed_get(args.base_url + path, cookie, args.timeout)
            local_rows.append((number, path, code, round(elapsed, 1)))
        with lock:
            rows.extend(local_rows)

    workers = max(1, min(args.concurrency, args.requests))
    with ThreadPoolExecutor(max_workers=workers) as pool:
        list(pool.map(worker, range(workers)))

    elapsed_total = time.time() - started
    rows.sort(key=lambda row: row[0])
    latencies = [row[3] for row in rows]
    errors = [row for row in rows if not (200 <= row[2] < 300)]

    if args.csv:
        path = Path(args.csv)
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("w", encoding="utf-8", newline="") as handle:
            writer = csv.writer(handle, delimiter=";")
            writer.writerow(["request_no", "endpoint", "http_status", "ms"])
            for row in rows:
                writer.writerow(row)

    print("Нагрузочный прогон API MailForge")
    print(f"  база:        {args.base_url}")
    print(f"  запросов:    {args.requests} (+{args.warmup} прогревочных), потоков: {args.concurrency}")
    print(f"  длительность: {elapsed_total:.1f} с, RPS ≈ {args.requests / elapsed_total:.1f}")
    print(f"  успешных:    {len(rows) - len(errors)} из {len(rows)}")
    if errors:
        print(f"  ошибок:      {len(errors)} (первые: {errors[:5]})")
    print("  время ответа, мс:")
    print(f"    min {min(latencies):.1f}  mean {sum(latencies) / len(latencies):.1f}"
          f"  p50 {percentile(latencies, 50):.1f}  p90 {percentile(latencies, 90):.1f}"
          f"  p95 {percentile(latencies, 95):.1f}  p99 {percentile(latencies, 99):.1f}"
          f"  max {max(latencies):.1f}")

    p95 = percentile(latencies, 95)
    passed = p95 <= args.threshold_ms and not errors
    print(f"  порог NFR-04: p95 <= {args.threshold_ms:.0f} мс -> {'выполнен' if p95 <= args.threshold_ms else 'НЕ выполнен'}")
    print(f"  итог: {'пройдено' if passed else 'не пройдено'}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
