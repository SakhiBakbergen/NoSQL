import csv
import statistics
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

SLO_P95_MS = 200.0
SLO_ERR_PCT = 1.0
LABELS = {"no_index": "Без индекса", "index": "С индексом"}


def pct(values, q):
    if not values:
        return None
    return values[min(len(values) - 1, max(0, int((len(values) - 1) * q + 0.5)))]


with open("metrics.csv", encoding="utf-8") as f:
    rows = list(csv.DictReader(f))
with open("runs.csv", encoding="utf-8") as f:
    runs = list(csv.DictReader(f))

phases = list(dict.fromkeys(r["phase"] for r in rows))
Path("charts").mkdir(exist_ok=True)

summary = []
lat_by_phase, ok_err = {}, {}
for ph in phases:
    pr = [r for r in rows if r["phase"] == ph]
    lat = [float(r["latency_ms"]) for r in pr if r["success"] == "1"]
    errors = sum(r["success"] != "1" for r in pr)
    s = sorted(lat)
    thr = [float(r["throughput_rps"]) for r in runs if r["phase"] == ph]
    err_rate = errors / len(pr) * 100
    p95 = pct(s, .95)
    summary.append({
        "phase": ph, "requests": len(pr), "errors": errors,
        "error_rate_%": round(err_rate, 3),
        "mean_ms": round(statistics.mean(lat), 3) if lat else None,
        "P50_ms": pct(s, .50), "P95_ms": p95, "P99_ms": pct(s, .99),
        "throughput_rps_mean": round(statistics.mean(thr), 2),
        "throughput_rps_min": min(thr), "throughput_rps_max": max(thr),
        "SLO": "OK" if (p95 is not None and p95 <= SLO_P95_MS
                        and err_rate < SLO_ERR_PCT) else "НАРУШЕНО",
    })
    lat_by_phase[ph] = lat
    ok_err[ph] = (len(pr) - errors, errors)

with open("summary.csv", "w", newline="", encoding="utf-8") as f:
    w = csv.DictWriter(f, fieldnames=list(summary[0].keys()))
    w.writeheader()
    w.writerows(summary)
for s in summary:
    print(s)

plt.figure(figsize=(8, 4))
for ph, lat in lat_by_phase.items():
    plt.plot(range(1, len(lat) + 1), lat, label=LABELS.get(ph, ph), alpha=.8)
plt.xlabel("Номер запроса"); plt.ylabel("Latency, мс")
plt.title("Задержка успешных запросов"); plt.legend()
plt.tight_layout(); plt.savefig("charts/latency.png", dpi=160); plt.close()

all_lat = [x for l in lat_by_phase.values() for x in l]
rng = (min(all_lat), max(all_lat))
plt.figure(figsize=(8, 4))
for ph, lat in lat_by_phase.items():
    plt.hist(lat, bins=30, range=rng, alpha=.6, label=LABELS.get(ph, ph))
plt.xlabel("Latency, мс"); plt.ylabel("Число запросов")
plt.title("Распределение задержек"); plt.legend()
plt.tight_layout(); plt.savefig("charts/histogram.png", dpi=160); plt.close()

plt.figure(figsize=(6, 4))
x = range(len(phases)); wdt = 0.38
plt.bar([i - wdt / 2 for i in x], [ok_err[p][0] for p in phases], wdt, label="Успех")
plt.bar([i + wdt / 2 for i in x], [ok_err[p][1] for p in phases], wdt, label="Ошибка")
plt.xticks(list(x), [LABELS.get(p, p) for p in phases])
plt.ylabel("Запросы"); plt.title("Результаты запросов"); plt.legend()
plt.tight_layout(); plt.savefig("charts/results.png", dpi=160); plt.close()
print("Графики сохранены в charts/")