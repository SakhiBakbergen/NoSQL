package com.example.catalog;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.util.ArrayList;
import java.util.List;

/** Доступ к коллекции products. Основной access pattern: category + диапазон price. */
public class ProductRepository {
    public static final String CATEGORY_PRICE_INDEX = "category_1_price_1";

    private final MongoCollection<Document> coll;

    public ProductRepository(MongoCollection<Document> coll) {
        this.coll = coll;
    }

    /** Обязательный уникальный индекс по артикулу. Его нельзя удалять. */
    public void ensureUniqueSkuIndex() {
        coll.createIndex(Indexes.ascending("sku"), new IndexOptions().unique(true).name("sku_unique"));
    }

    /** Оптимизация: составной индекс под основной запрос. */
    public void createCategoryPriceIndex() {
        coll.createIndex(Indexes.ascending("category", "price"),
                new IndexOptions().name(CATEGORY_PRICE_INDEX));
    }

    public void dropCategoryPriceIndex() {
        try {
            coll.dropIndex(CATEGORY_PRICE_INDEX);
        } catch (com.mongodb.MongoCommandException e) {
            // индекса нет (код 27 IndexNotFound) - это нормально
            if (e.getErrorCode() != 27) throw e;
        }
    }

    // ---------- CRUD ----------

    public void create(Document product) {
        coll.insertOne(product);
    }

    public Document findBySku(String sku) {
        return coll.find(Filters.eq("sku", sku)).first();
    }

    public long updatePrice(String sku, double newPrice) {
        return coll.updateOne(Filters.eq("sku", sku), Updates.set("price", newPrice)).getModifiedCount();
    }

    public long deleteBySku(String sku) {
        return coll.deleteOne(Filters.eq("sku", sku)).getDeletedCount();
    }

    // ---------- Access pattern ----------

    private Bson categoryPriceFilter(String category, double min, double max) {
        return Filters.and(Filters.eq("category", category), Filters.gte("price", min), Filters.lte("price", max));
    }

    public List<Document> findByCategoryAndPrice(String category, double min, double max) {
        return coll.find(categoryPriceFilter(category, min, max)).into(new ArrayList<>());
    }

    public Document explain(String category, double min, double max) {
        return coll.find(categoryPriceFilter(category, min, max))
                .explain(com.mongodb.ExplainVerbosity.EXECUTION_STATS);
    }

    public long count() {
        return coll.countDocuments();
    }
}
