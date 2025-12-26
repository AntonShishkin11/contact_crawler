# Contact Crawler

Многопоточное backend-приложение для постановки и выполнения задач веб-краулинга.
Проект реализован в рамках дисциплины  
**«Теория и практика многопоточности»**.

Приложение позволяет:
- создавать задачи краулинга;
- выполнять их асинхронно с ограничением количества параллельных задач;
- отслеживать статус и прогресс выполнения;
- отменять и повторно запускать задачи;
- получать результаты через REST API.

---

## Технологии

- Java 17
- Spring Boot
- Spring Web (MVC)
- Spring Data JPA
- H2 (in-memory)
- ExecutorService (кастомный пул потоков)
- Maven

---

## Запуск проекта

### Требования
- Java 17
- Maven
- IntelliJ IDEA Community Edition (или аналог)

### Запуск
1. Открыть проект в IntelliJ IDEA
2. Запустить класс:

```
com.example.contact_crawler.ContactCrawlerApplication
```

После запуска приложение будет доступно по адресу:

```
http://localhost:8080
```

---

## API

### Создание задачи

**POST** `/crawl`

```bash
curl -X POST http://localhost:8080/crawl \
  -H "Content-Type: application/json" \
  -d '{"seedUrls": ["https://example.com"]}'
```

Ответ:
```json
{
  "id": 1,
  "createdAt": "2025-12-26T22:20:33",
  "startedAt": null,
  "finishedAt": null,
  "status": "QUEUED",
  "progress": 0,
  "seedUrls": "https://example.com"
}
```

---

### Получение задачи по id

**GET** `/crawl/{id}`

```bash
curl http://localhost:8080/crawl/1
```

---

### Получение списка задач

**GET** `/crawl?page=0&size=10`

```bash
curl http://localhost:8080/crawl
```

---

### Отмена задачи

**POST** `/crawl/{id}/cancel`

```bash
curl -X POST http://localhost:8080/crawl/1/cancel
```

---

### Повторный запуск задачи

Доступно только для задач в статусе `FAILED`.

**POST** `/crawl/{id}/retry`

```bash
curl -X POST http://localhost:8080/crawl/1/retry
```

---

## Статусы задач

- `QUEUED` — задача ожидает выполнения
- `RUNNING` — задача выполняется
- `DONE` — задача успешно завершена
- `FAILED` — задача завершилась с ошибкой
- `CANCELLED` — задача отменена пользователем

---

## Особенности реализации

- Используется кастомный `ExecutorService`
- Ограничение на количество одновременно выполняемых задач
- Потокобезопасная логика запуска задач
- DTO + Mapper, Entity не отдаются наружу
- Валидация входных данных
- Централизованная обработка ошибок
- Хранение данных в H2 (in-memory)

