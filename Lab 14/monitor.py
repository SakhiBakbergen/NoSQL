import csv
import json
import os
import random
import time
from datetime import datetime, timezone

from pymongo import ASCENDING, MongoClient
from pymongo.errors import PyMongoError

DB_NAME = "lab14_monitoring"
COLL_NAME = "students"
SOURCE = "lab14"
N_DOCS = 500
N_REQUESTS = 200
WARMUP = 20
RUNS = 3
SEED = 14


def seed_data(coll):
    random.seed(SEED)
    coll.delete_many({"source": SOURCE})
    coll.insert_many([
        {
            "source": SOURCE,
            "student_id": i,
            "name": f"Student {i:04d}",
            "group": f"G-{i % 20 + 1:02d}",
            "year": i % 4 + 1,
            "gpa": round(random.uniform(2.0, 4.0), 2),
        }
        for i in range(N_DOCS)
    ])


def read_profile(coll, student_id):
    try:
        doc = coll.find_one({"source": SOURCE, "student_id": student_id})
        return 1 if doc is not None else 0
    except PyMongoError:
        return 0


def run_phase(coll, phase, writer_metrics, writer_runs):
    for run in range(1, RUNS + 1):
        for _ in range(WARMUP):
            read_profile(coll, random.randrange(N_DOCS))

        errors = 0
        t_start = time.perf_counter()
        for _ in range(N_REQUESTS):
            sid = random.randrange(N_DOCS)
            started = time.perf_counter()
            success = read_profile(coll, sid)
            elapsed_ms = (time.perf_counter() - started) * 1000
            errors += 1 - success
            writer_metrics.writerow([
                phase, run, datetime.now(timezone.utc).isoformat(),
                round(elapsed_ms, 3), success,
            ])
        total_s = time.perf_counter() - t_start
        writer_runs.writerow([
            phase, run, N_REQUESTS, errors,
            round(total_s, 4), round(N_REQUESTS / total_s, 2),
        ])
        print(f"{phase} run {run}: {N_REQUESTS / total_s:.1f} req/s, errors={errors}")


def explain_stats(coll, student_id=25):
    res = coll.database.command({
        "explain": {"find": COLL_NAME,
                    "filter": {"source": SOURCE, "student_id": student_id}},
        "verbosity": "executionStats",
    })
    es = res["executionStats"]
    plan = json.dumps(res["queryPlanner"]["winningPlan"])
    return {
        "stage": "IXSCAN" if "IXSCAN" in plan else
                 "COLLSCAN" if "COLLSCAN" in plan else "other",
        "nReturned": es["nReturned"],
        "totalDocsExamined": es["totalDocsExamined"],
        "totalKeysExamined": es["totalKeysExamined"],
        "executionTimeMillis": es["executionTimeMillis"],
    }


def server_status(client):
    try:
        s = client.admin.command("serverStatus")
        return {"connections": s.get("connections"),
                "opcounters": s.get("opcounters")}
    except PyMongoError as e:
        return {"error": f"serverStatus недоступен: {e}"}


def main():
    uri = os.getenv("MONGO_URI", "mongodb://localhost:27017")
    client = MongoClient(uri, serverSelectionTimeoutMS=3000)
    client.admin.command("ping")
    coll = client[DB_NAME][COLL_NAME]
    seed_data(coll)

    explain = {}
    status = {"before": server_status(client)}
    random.seed(SEED)

    with open("metrics.csv", "w", newline="", encoding="utf-8") as fm, \
         open("runs.csv", "w", newline="", encoding="utf-8") as fr:
        wm, wr = csv.writer(fm), csv.writer(fr)
        wm.writerow(["phase", "run", "timestamp", "latency_ms", "success"])
        wr.writerow(["phase", "run", "requests", "errors",
                     "elapsed_s", "throughput_rps"])

        coll.drop_indexes()
        explain["no_index"] = explain_stats(coll)
        run_phase(coll, "no_index", wm, wr)

        coll.create_index([("source", ASCENDING), ("student_id", ASCENDING)])
        explain["index"] = explain_stats(coll)
        run_phase(coll, "index", wm, wr)

    status["after"] = server_status(client)
    with open("explain.json", "w", encoding="utf-8") as f:
        json.dump(explain, f, indent=2, ensure_ascii=False)
    with open("server_status.json", "w", encoding="utf-8") as f:
        json.dump(status, f, indent=2, ensure_ascii=False, default=str)

    print("explain:", json.dumps(explain, indent=2))
    client.close()


if __name__ == "__main__":
    main()