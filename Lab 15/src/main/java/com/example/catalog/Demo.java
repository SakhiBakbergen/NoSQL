package com.example.catalog;

import com.mongodb.MongoTimeoutException;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import org.bson.Document;

import java.util.List;

/** Демонстрация: версии, 3 сценария доступа, 4 операции CRUD, E11000. */
public class Demo {
    public static void main(String[] args) {
        try (MongoClient client = Db.connect()) {
            String version = client.getDatabase("admin")
                    .runCommand(new Document("buildInfo", 1)).getString("version");
            System.out.println("MongoDB версия: " + version);
            System.out.println("Java версия: " + System.getProperty("java.version"));

            var coll = client.getDatabase(Db.DB_NAME).getCollection(Db.COLLECTION);
            ProductRepository repo = new ProductRepository(coll);
            repo.ensureUniqueSkuIndex();
            if (repo.count() == 0) DataLoader.reload(coll, 1000);
            System.out.println("Записей в коллекции: " + repo.count());

            System.out.println("\n--- Сценарий 1: поиск по артикулу ---");
            System.out.println(repo.findBySku("SKU-000001"));

            System.out.println("\n--- Сценарий 2: категория + диапазон цены ---");
            List<Document> found = repo.findByCategoryAndPrice("books", 100, 300);
            System.out.println("Найдено: " + found.size());

            System.out.println("\n--- Сценарий 3: план запроса (explain) ---");
            Document ex = repo.explain("books", 100, 300);
            Document stats = ex.get("executionStats", Document.class);
            System.out.println("nReturned=" + stats.get("nReturned")
                    + ", totalDocsExamined=" + stats.get("totalDocsExamined")
                    + ", executionTimeMillis=" + stats.get("executionTimeMillis"));

            System.out.println("\n--- CRUD ---");
            repo.deleteBySku("TEST-1"); // чистим остатки прошлого запуска
            repo.create(new Document("sku", "TEST-1").append("name", "Test").append("category", "books").append("price", 99.9));
            System.out.println("CREATE: " + repo.findBySku("TEST-1"));
            repo.updatePrice("TEST-1", 149.0);
            System.out.println("UPDATE: " + repo.findBySku("TEST-1"));
            try {
                repo.create(new Document("sku", "TEST-1").append("name", "Dup").append("category", "books").append("price", 1.0));
            } catch (MongoWriteException e) {
                System.out.println("Повтор ключа: код " + e.getError().getCode() + " (ожидается 11000)");
            }
            System.out.println("DELETE удалено: " + repo.deleteBySku("TEST-1"));
            System.out.println("READ после удаления: " + repo.findBySku("TEST-1"));
        } catch (MongoTimeoutException e) {
            System.err.println("Контролируемая ошибка: база данных недоступна. Проверьте MONGO_URI и запуск MongoDB.");
            System.exit(1);
        }
    }
}
