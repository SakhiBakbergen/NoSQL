package com.example.catalog;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Загрузка синтетических данных (фиксированный seed = воспроизводимость). */
public class DataLoader {
    public static final String[] CATEGORIES = {
            "electronics", "books", "toys", "clothing", "sports",
            "home", "garden", "beauty", "auto", "food"};

    public static List<Document> generate(int n) {
        Random rnd = new Random(42);
        List<Document> docs = new ArrayList<>(n);
        for (int i = 1; i <= n; i++) {
            docs.add(new Document("sku", String.format("SKU-%06d", i))
                    .append("name", "Product " + i)
                    .append("category", CATEGORIES[rnd.nextInt(CATEGORIES.length)])
                    .append("price", Math.round((5 + rnd.nextDouble() * 995) * 100) / 100.0));
        }
        return docs;
    }

    /** Полностью пересоздаёт коллекцию с n записями и обязательным индексом sku. */
    public static void reload(MongoCollection<Document> coll, int n) {
        coll.drop();
        new ProductRepository(coll).ensureUniqueSkuIndex();
        coll.insertMany(generate(n));
    }

    public static void main(String[] args) {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        try (MongoClient client = Db.connect()) {
            MongoCollection<Document> coll = client.getDatabase(Db.DB_NAME).getCollection(Db.COLLECTION);
            reload(coll, n);
            System.out.println("Загружено записей: " + coll.countDocuments());
        }
    }
}
