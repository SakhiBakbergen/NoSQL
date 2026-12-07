# Лабораторная №15, вариант 1: Каталог товаров (MongoDB)

Фильтрация по категории и цене, оптимизация составным индексом `{category: 1, price: 1}`.

## Требования
- JDK 21, Maven 3.9+ (встроенный в IntelliJ подойдёт)
- MongoDB 7+ локально (`mongodb://localhost:27017`) или в Docker:
  `docker run -d --name mongo-lab15 -p 27017:27017 mongo:7`
- Python 3 + matplotlib/pandas (только для графика)

## Настройка
Скопируйте `.env.example` и задайте переменную окружения `MONGO_URI`
(по умолчанию `mongodb://localhost:27017`). Пароли в репозиторий не коммитить.

## Запуск
```
mvn compile
mvn exec:java -Dexec.mainClass=com.example.catalog.DataLoader     # загрузка 1000 записей
mvn exec:java -Dexec.mainClass=com.example.catalog.Demo           # сценарии и CRUD
mvn exec:java -Dexec.mainClass=com.example.catalog.Benchmark      # до/после индекса
python plot.py                                                    # график results/p95.png
mvn test                                                          # функциональные тесты
```
Сырые измерения: `results/raw_latency.csv`, сводка: `results/summary.csv`.

## Модель данных
Коллекция `lab15_demo.products`: `sku` (уникальный), `name`, `category`, `price`.

## Access patterns
1. Поиск по `sku` (уникальный индекс).
2. Фильтр `category` + диапазон `price` (основной, оптимизируется составным индексом).
3. Анализ плана запроса через `explain("executionStats")`.

## Индексы
- `sku_unique` - обязательный, не удалять.
- `category_1_price_1` - оптимизация (в бенчмарке режим "до" без него, "после" с ним).

## Пользователь только для чтения (для теста запрещённой записи)
В mongosh на учебном стенде:
```
use lab15_demo
db.createUser({user: "reader", pwd: "CHANGE_ME", roles: [{role: "read", db: "lab15_demo"}]})
```
Затем `MONGO_URI_READONLY=mongodb://reader:CHANGE_ME@localhost:27017/?authSource=lab15_demo`.
Если переменная не задана, этот тест пропускается. Если MongoDB запущена без авторизации,
тест не покажет отказ: для проверки включите `--auth`.

## Тест отказа
Тест `unavailableDbGivesControlledError` подключается к недоступному порту и ожидает
`MongoTimeoutException` (таймаут 500 мс). Для ручной проверки остановите ТОЛЬКО учебный контейнер
(`docker stop mongo-lab15`), запустите Demo (должно быть сообщение об ошибке), затем
`docker start mongo-lab15` и зафиксируйте время восстановления.

## Ограничения
- Бенчмарк последовательный, не конкурентный; 1000 записей - малый объём, эффект индекса может быть небольшим.
- Индекс ускоряет чтение, но замедляет запись и занимает память.
- Репликация не используется (один узел); восстановление: перезапуск и загрузка `DataLoader`.
- Результаты зависят от машины; в отчёт вносите только реально измеренные числа.
