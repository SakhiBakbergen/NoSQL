package com.example.catalog;

import com.mongodb.client.MongoClient;
import org.bson.Document;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Последовательный микробенчмарк: запрос category + price.
 * Режимы: "до" (только индекс sku) и "после" (+ индекс category,price).
 * 3 повтора по 200 операций, прогрев 30 операций.
 * Результаты: results/raw_latency.csv (сырые), results/summary.csv (сводка).
 */
public class Benchmark {
    static final int RECORDS = 1000;
    static final int REPEATS = 3;
    static final int OPS = 200;
    static final int WARMUP = 30;

    public static void main(String[] args) throws IOException {
        Files.createDirectories(Path.of("results"));
        try (MongoClient client = Db.connect();
             PrintWriter raw = new PrintWriter(Files.newBufferedWriter(Path.of("results/raw_latency.csv")));
             PrintWriter sum = new PrintWriter(Files.newBufferedWriter(Path.of("results/summary.csv")))) {

            client.getDatabase("admin").runCommand(new Document("ping", 1));
            var coll = client.getDatabase(Db.DB_NAME).getCollection(Db.COLLECTION);
            ProductRepository repo = new ProductRepository(coll);

            DataLoader.reload(coll, RECORDS); // одинаковые данные для обоих режимов
            System.out.println("Записей: " + repo.count());

            raw.println("mode,repeat,op,latency_ms");
            sum.println("mode,repeat,p50_ms,p95_ms,p99_ms,ops_per_s,errors");

            for (String mode : new String[]{"before", "after"}) {
                repo.dropCategoryPriceIndex();
                if (mode.equals("after")) repo.createCategoryPriceIndex();

                for (int i = 0; i < WARMUP; i++) query(repo, i); // прогрев

                for (int r = 1; r <= REPEATS; r++) {
                    List<Double> lat = new ArrayList<>();
                    int errors = 0;
                    long start = System.nanoTime();
                    for (int i = 0; i < OPS; i++) {
                        long t = System.nanoTime();
                        try {
                            query(repo, i);
                            double ms = (System.nanoTime() - t) / 1_000_000.0;
                            lat.add(ms);
                            raw.printf(java.util.Locale.US, "%s,%d,%d,%.4f%n", mode, r, i, ms);
                        } catch (Exception e) {
                            errors++;
                        }
                    }
                    double elapsed = (System.nanoTime() - start) / 1e9;
                    Collections.sort(lat);
                    double p50 = pct(lat, 0.50), p95 = pct(lat, 0.95), p99 = pct(lat, 0.99);
                    double ops = lat.size() / elapsed;
                    sum.printf(java.util.Locale.US, "%s,%d,%.3f,%.3f,%.3f,%.1f,%d%n", mode, r, p50, p95, p99, ops, errors);
                    System.out.printf(java.util.Locale.US,
                            "%-6s повтор %d: P50=%.3f P95=%.3f P99=%.3f мс, %.1f оп/с, ошибок=%d%n",
                            mode, r, p50, p95, p99, ops, errors);
                }
            }
            // после бенчмарка оставляем составной индекс; sku-индекс никогда не удаляется
        }
    }

    /** Одинаковый набор запросов в обоих режимах: 10 категорий, 5 диапазонов цены. */
    static void query(ProductRepository repo, int i) {
        String cat = DataLoader.CATEGORIES[i % DataLoader.CATEGORIES.length];
        double min = (i % 5) * 100;
        repo.findByCategoryAndPrice(cat, min, min + 100);
    }

    static double pct(List<Double> sorted, double q) {
        if (sorted.isEmpty()) return Double.NaN;
        int idx = (int) Math.ceil(q * sorted.size()) - 1;
        return sorted.get(Math.max(idx, 0));
    }
}
