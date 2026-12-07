"""График P95 по режимам. Запуск: pip install matplotlib pandas && python plot.py"""
import pandas as pd
import matplotlib.pyplot as plt

df = pd.read_csv("results/summary.csv")
g = df.groupby("mode")["p95_ms"].agg(["mean", "min", "max"]).reindex(["before", "after"])
ax = g["mean"].plot(kind="bar", yerr=[g["mean"] - g["min"], g["max"] - g["mean"]], capsize=5, rot=0)
ax.set_ylabel("P95, мс")
ax.set_title("P95: до и после индекса (category, price)")
plt.tight_layout()
plt.savefig("results/p95.png", dpi=150)
print(g)
