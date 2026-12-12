#!/usr/bin/env python3
"""Замер доступности MailForge по /actuator/health для NFR-05 (>= 99%).

Скрипт опрашивает health-эндпоинт с заданным интервалом, пишет каждый
результат в CSV и считает доступность как долю успешных опросов:

    доступность = успешные_опросы / все_опросы * 100%

Успех — HTTP 200 и в теле JSON "status": "UP" (проверка БД входит в
health по умолчанию, поэтому отказ БД тоже виден).

Запускать на машине, которая дежурит весь период пилота (01.05 – 30.05.2027):
    python docs/tests/tools/availability_probe.py \
        --base-url http://localhost:8080 \
        --interval 60 --duration 30d \
        --csv docs/tests/availability-pilot.csv

Скриншот для отчёта: окно терминала с итоговой строкой после прогона
или страница http://localhost:8080/actuator/health.
"""

import argparse
import csv
import json
import re
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

HEALTH_PATH = "/actuator/health"
UNIT_SECONDS = {"s": 1, "m": 60, "h": 3600, "d": 86400}


def parse_duration(text):
    match = re.fullmatch(r"\s*(\d+)\s*([smhd])\s*", text)
    if not match:
        raise argparse.ArgumentTypeError("длительность в формате 30s, 10m, 6h, 14d")
    return int(match.group(1)) * UNIT_SECONDS[match.group(2)]


def probe(url, timeout):
    """Возвращает (ok, http_code, latency_ms, note)."""
    started = time.perf_counter()
    try:
        with urllib.request.urlopen(url, timeout=timeout) as response:
            body = response.read().decode("utf-8", "replace")
            code = response.status
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", "replace")
        code = error.code
    except (urllib.error.URLError, TimeoutError, OSError) as error:
        return False, 0, (time.perf_counter() - started) * 1000.0, str(error)[:120]

    latency = (time.perf_counter() - started) * 1000.0
    status = ""
    try:
        status = json.loads(body).get("status", "")
    except json.JSONDecodeError:
        return False, code, latency, "ответ не JSON"
    ok = code == 200 and status == "UP"
    return ok, code, latency, status or "нет поля status"


def main():
    parser = argparse.ArgumentParser(description="Замер доступности MailForge (NFR-05)")
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--interval", type=int, default=60, help="интервал опроса, с")
    parser.add_argument("--duration", type=parse_duration, default=parse_duration("30d"),
                        help="длительность окна: 30s, 10m, 6h, 14d")
    parser.add_argument("--timeout", type=float, default=10.0, help="таймаут опроса, с")
    parser.add_argument("--csv", default="", help="куда писать журнал опросов")
    args = parser.parse_args()

    url = args.base_url + HEALTH_PATH
    handle = None
    writer = None
    if args.csv:
        path = Path(args.csv)
        path.parent.mkdir(parents=True, exist_ok=True)
        handle = path.open("w", encoding="utf-8", newline="")
        writer = csv.writer(handle, delimiter=";")
        writer.writerow(["checked_at", "ok", "http_status", "ms", "note"])

    started = time.monotonic()
    checks = 0
    failures = 0
    print(f"Замер доступности: {url}, интервал {args.interval} с, окно {args.duration} с")
    try:
        while True:
            now = datetime.now(timezone.utc).isoformat(timespec="seconds")
            ok, code, latency, note = probe(url, args.timeout)
            checks += 1
            if not ok:
                failures += 1
            if writer:
                writer.writerow([now, "UP" if ok else "DOWN", code, round(latency, 1), note])
                handle.flush()
            print(f"{now}  {'UP  ' if ok else 'DOWN'}  HTTP {code:>3}  {latency:7.1f} мс  {note}")
            elapsed = time.monotonic() - started
            if elapsed + args.interval > args.duration:
                break
            time.sleep(args.interval)
    except KeyboardInterrupt:
        print("\nОстановлено пользователем, считаю по фактическим опросам.")
    finally:
        if handle:
            handle.close()

    availability = 100.0 * (checks - failures) / checks if checks else 0.0
    print()
    print(f"Опросов: {checks}, недоступен: {failures}")
    print(f"Доступность: {availability:.2f}% (порог NFR-05: >= 99%) -> "
          f"{'выполнен' if availability >= 99.0 else 'НЕ выполнен'}")
    if checks < 100:
        print("Внимание: мало опросов для репрезентативного замера (нужно всё окно пилота).")
    return 0 if availability >= 99.0 else 1


if __name__ == "__main__":
    sys.exit(main())
