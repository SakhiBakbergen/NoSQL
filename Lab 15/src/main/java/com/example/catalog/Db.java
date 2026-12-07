package com.example.catalog;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;

import java.util.concurrent.TimeUnit;

/** Создание подключения. URI берётся из переменной окружения MONGO_URI. */
public final class Db {
    public static final String DB_NAME = "lab15_demo";
    public static final String COLLECTION = "products";

    private Db() {}

    public static String uri() {
        String uri = System.getenv("MONGO_URI");
        return (uri == null || uri.isBlank()) ? "mongodb://localhost:27017" : uri;
    }

    public static MongoClient connect(String uri, int timeoutMs) {
        MongoClientSettings settings = MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(uri))
                .applyToClusterSettings(b -> b.serverSelectionTimeout(timeoutMs, TimeUnit.MILLISECONDS))
                .applyToSocketSettings(b -> b.connectTimeout(timeoutMs, TimeUnit.MILLISECONDS))
                .build();
        return MongoClients.create(settings);
    }

    public static MongoClient connect() {
        return connect(uri(), 3000);
    }
}
