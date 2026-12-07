package com.example.catalog;

import com.mongodb.MongoSecurityException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.MongoWriteException;
import com.mongodb.MongoCommandException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

/** Функциональные тесты. Нужна запущенная MongoDB (MONGO_URI). Используется отдельная БД lab15_test. */
class ProductRepositoryTest {
    static MongoClient client;
    MongoCollection<Document> coll;
    ProductRepository repo;

    @BeforeAll
    static void connect() {
        client = Db.connect();
    }

    @AfterAll
    static void close() {
        client.getDatabase("lab15_test").drop();
        client.close();
    }

    @BeforeEach
    void setUp() {
        coll = client.getDatabase("lab15_test").getCollection("products");
        coll.drop();
        repo = new ProductRepository(coll);
        repo.ensureUniqueSkuIndex();
    }

    static Document product(String sku, double price) {
        return new Document("sku", sku).append("name", "N").append("category", "books").append("price", price);
    }

    @Test
    void createRecord() {
        repo.create(product("A-1", 10));
        assertNotNull(repo.findBySku("A-1"));
    }

    @Test
    void duplicateKeyGivesE11000() {
        repo.create(product("A-1", 10));
        MongoWriteException e = assertThrows(MongoWriteException.class, () -> repo.create(product("A-1", 20)));
        assertEquals(11000, e.getError().getCode());
    }

    @Test
    void readAndUpdate() {
        repo.create(product("A-1", 10));
        assertEquals(1, repo.updatePrice("A-1", 55.5));
        assertEquals(55.5, repo.findBySku("A-1").getDouble("price"));
    }

    @Test
    void deleteRecord() {
        repo.create(product("A-1", 10));
        assertEquals(1, repo.deleteBySku("A-1"));
        assertNull(repo.findBySku("A-1"));
    }

    @Test
    void categoryPriceQuery() {
        repo.create(product("A-1", 10));
        repo.create(product("A-2", 150));
        repo.create(product("A-3", 500));
        assertEquals(1, repo.findByCategoryAndPrice("books", 100, 200).size());
    }

    @Test
    void compositeIndexIsUsed() {
        DataLoader.reload(coll, 1000);
        repo.createCategoryPriceIndex();
        String plan = repo.explain("books", 100, 300).toJson();
        assertTrue(plan.contains("IXSCAN"), "ожидается IXSCAN в плане запроса");
        assertTrue(plan.contains(ProductRepository.CATEGORY_PRICE_INDEX));
    }

    /** Нужен пользователь только для чтения: см. README. Иначе тест пропускается. */
    @Test
    void readOnlyUserCannotWrite() {
        String uri = System.getenv("MONGO_URI_READONLY");
        Assumptions.assumeTrue(uri != null && !uri.isBlank(), "MONGO_URI_READONLY не задан");
        try (MongoClient ro = Db.connect(uri, 3000)) {
            var roColl = ro.getDatabase(Db.DB_NAME).getCollection(Db.COLLECTION);
            RuntimeException e = assertThrows(RuntimeException.class,
                    () -> roColl.insertOne(product("RO-1", 1)));
            // отказ в доступе (код 13), а не "ресурс не найден"
            assertTrue(e instanceof MongoWriteException || e instanceof MongoCommandException
                    || e instanceof MongoSecurityException, "неожиданный тип: " + e);
            if (e instanceof MongoCommandException mc) assertEquals(13, mc.getErrorCode());
            if (e instanceof MongoWriteException mw) assertEquals(13, mw.getError().getCode());
        }
    }

    @Test
    void unavailableDbGivesControlledError() {
        // порт 1 - заведомо недоступен; контролируемая ошибка вместо зависания
        try (MongoClient bad = Db.connect("mongodb://localhost:1", 500)) {
            ProductRepository badRepo = new ProductRepository(
                    bad.getDatabase("x").getCollection("y"));
            assertThrows(MongoTimeoutException.class, () -> badRepo.findBySku("A-1"));
        }
    }
}
