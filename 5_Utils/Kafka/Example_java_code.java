//-------------------------------------------- Началась пара Producer + Consumer --------------------------------------------
/*
<dependency>
    <groupId>org.apache.kafka</groupId>
    <artifactId>kafka-clients</artifactId>
    <version>3.7.0</version>
</dependency>
*/

package com.example.kafka;

import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;

import java.util.Properties;
import java.util.concurrent.ExecutionException;

/**
 * Демонстрация "уровней в Java" при работе с Kafka Producer.
 *
 * Слои (сверху вниз):
 *   1. Ваш код (бизнес-логика)          -> формирует ProducerRecord и вызывает send()
 *   2. Объект KafkaProducer              -> экземпляр класса из kafka-clients
 *   3. Внутренние компоненты             -> RecordAccumulator, Sender-поток,
 *                                           NetworkClient, Partitioner
 *   4. Kafka Broker                      -> лидер партиции принимает ProduceRequest
 */
public class ProducerLayersDemo {

    // ------------------------------------------------------------------
    // СЛОЙ 1. БИЗНЕС-ЛОГИКА (ваш код)
    // ------------------------------------------------------------------
    public static void main(String[] args) throws Exception {

        // ------------------------------------------------------------------
        // СЛОЙ 2. СОЗДАНИЕ ОБЪЕКТА-ПРОИЗВОДИТЕЛЯ (KafkaProducer)
        // ------------------------------------------------------------------
        // Properties — это "паспорт" клиента. Из них библиотека строит:
        //   - Serializer'ы ключа/значения
        //   - Partitioner (или берёт DefaultPartitioner)
        //   - RecordAccumulator (буфер батчей)
        //   - Sender-поток (фоновый I/O)
        //   - NetworkClient (сетевой стек)
        Properties props = new Properties();

        // Адреса bootstrap-серверов: нужны ТОЛЬКО для получения метаданных
        // (карты кластера: кто лидер каждой партиции).
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                  "broker1:9092,broker2:9092,broker3:9092");

        // Идентификатор клиента — виден в логах брокера и в метриках.
        props.put(ProducerConfig.CLIENT_ID_CONFIG, "demo-producer-1");

        // Сериализаторы: превращают Java-объекты в byte[] перед отправкой.
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                  StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                  StringSerializer.class.getName());

        // Как гарантировать доставку: acks=all -> ждём подтверждения от всех ISR.
        // ISR (In-Sync Replicas) — это набор реплик партиции, которые синхронизированы с лидером и не отстают от него больше, чем на replica.lag.time.max.ms (по умолчанию 30 секунд).
        // acks — сколько подтверждений ждёт producer. 0 - Producer не ждёт никакого ответа. Отправил и забыл. 1 - Ждём подтверждения только от лидера. all (или -1) - Ждём подтверждения от лидера и всех реплик из ISR.
        props.put(ProducerConfig.ACKS_CONFIG, "all");

        // Идемпотентность: защита от дублей при ретраях.
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);

        // Стратегия выбора партиции.
        // Вариант А (по умолчанию): не задаём ничего -> используется
        //   встроенный партиционер (murmur2(key) % numPartitions + sticky для null-key).
        // Вариант Б: подменяем своим:
        // props.put(ProducerConfig.PARTITIONER_CLASS_CONFIG,
        //           "com.example.kafka.MyPartitioner");

        // ------------------------------------------------------------------
        // Слой 2 (продолжение): сам KafkaProducer.
        // ------------------------------------------------------------------
        // ВАЖНО: KafkaProducer потокобезопасен. Один экземпляр на приложение.
        // При создании внутри стартует фоновый Sender-поток — это СЛОЙ 3.
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(props)) {

            // --------------------------------------------------------------
            // СЛОЙ 1 (продолжение): формируем записи и шлём их.
            // --------------------------------------------------------------
            String topic = "orders";

            // --- Пример 1. С ключом ---
            // Ключ определяет партицию: все заказы одного user_id попадут
            // в одну партицию -> порядок для этого ключа гарантирован.
            ProducerRecord<String, String> rec1 =
                    new ProducerRecord<>(topic, "user-42", "order-1001 created");

            // --- Пример 2. Без ключа и без партиции ---
            // Партиционер выберет партицию sticky-стратегией (липкий батч).
            ProducerRecord<String, String> rec2 =
                    new ProducerRecord<>(topic, "heartbeat");

            // --- Пример 3. Явное указание партиции ---
            // Partitioner не вызывается — мы сами решили, куда писать.
            // (Партиция 0 должна существовать, иначе будет ошибка.)
            ProducerRecord<String, String> rec3 =
                    new ProducerRecord<>(topic, 0, "user-42", "order-1001 paid");

            // --------------------------------------------------------------
            // СЛОЙ 2/3: send() кладёт запись в RecordAccumulator.
            // Реальная отправка на брокер делает Sender-поток асинхронно.
            // --------------------------------------------------------------
            sendAsync(producer, rec1);
            sendAsync(producer, rec2);

            // --------------------------------------------------------------
            // СЛОЙ 2/3: синхронная отправка через .get().
            // Блокирует текущий поток до получения ack от брокера.
            // --------------------------------------------------------------
            RecordMetadata meta = producer.send(rec3).get(); // ждём ack
            System.out.printf(
                    "SYNC OK -> topic=%s partition=%d offset=%d%n",
                    meta.topic(), meta.partition(), meta.offset());
        }
        // try-with-resources вызывает producer.close() ->
        // flush() остатка батчей + остановка Sender-потока.
    }

    // ------------------------------------------------------------------
    // СЛОЙ 1/2: асинхронная отправка с колбэком.
    // send() возвращает Future<RecordMetadata>, но мы им не пользуемся,
    // а вешаем Callback — он вызовется из Sender-потока (СЛОЙ 3).
    // ------------------------------------------------------------------
    private static void sendAsync(KafkaProducer<String, String> producer,
                                  ProducerRecord<String, String> record) {
        producer.send(record, (metadata, exception) -> {
            if (exception != null) {
                // Ошибки уровня сети, таймауты, отказ брокера и т.п.
                System.err.println("ASYNC FAIL: " + exception.getMessage());
                return;
            }
            // metadata.partition() -> какая партиция реально выбрана.
            // metadata.offset()    -> позиция записи в логе этой партиции.
            System.out.printf(
                    "ASYNC OK -> key=%s topic=%s partition=%d offset=%d%n",
                    record.key(), metadata.topic(),
                    metadata.partition(), metadata.offset());
        });
    }
}

/*

Слой 1 — «ваш код»
    Пакет com.example.kafka, класс ProducerLayersDemo.
    main формирует ProducerRecord и решает, что, когда и с каким ключом отправлять.
    Именно здесь вы отвечаете за бизнес-смысл: «заказ создан», «платёж прошёл» и т.п.

Слой 2 — «объект-производитель» KafkaProducer
    new KafkaProducer<>(props) — экземпляр класса из kafka-clients.
    Через props вы настраиваете сериализаторы, партиционер, acks, идемпотентность.
    Объект потокобезопасен — держите его один на приложение.
    В close() библиотека делает flush() и гасит фоновые потоки.

Слой 3 — внутренние компоненты (не видны в коде, но работают)
    RecordAccumulator — буфер, куда send() складывает записи.
    Sender — отдельный поток, который забирает батчи и шлёт их по сети.
    NetworkClient — TCP-соединения с брокерами.
    Partitioner — выбирает номер партиции:
        если задан ключ → murmur2(key) % numPartitions;
        если ключ null → sticky-стратегия (липкий батч);
        если задан номер партиции в ProducerRecord → Partitioner не вызывается.

    Metadata — локальный кэш карты кластера, полученный от bootstrap-брокеров. При NotLeaderForPartition клиент сам обновит его и повторит запрос.


Слой 4 — брокер
    Лидер партиции принимает ProduceRequest, пишет в лог, отвечает RecordMetadata.
    Клиент получает ack и вызывает Callback (асинхронный путь) или отпускает Future.get() (синхронный путь).

    Ваш код (Слой 1)                                ← ProducerLayersDemo.main
            │  producer.send(record)
            ▼
    KafkaProducer (Слой 2)                          ← объект из kafka-clients
            │  кладёт запись в RecordAccumulator
            ▼
    Внутренние компоненты (Слой 3)                  ← Sender, NetworkClient, Partitioner
            │  ProduceRequest по TCP
            ▼
    Kafka Broker (Слой 4)                           ← лидер партиции
*/

//-----------------------------------------
/*
<dependency>
    <groupId>org.apache.kafka</groupId>
    <artifactId>kafka-clients</artifactId>
    <version>3.7.0</version>
</dependency>
*/

package com.example.kafka;

import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.time.Duration;
import java.util.Collections;
import java.util.Properties;

/**
 * Демонстрация "уровней в Java" при работе с Kafka Consumer.
 *
 * Слои (сверху вниз):
 *   1. Ваш код (бизнес-логика)       -> poll-цикл, обработка записей, commit
 *   2. Объект KafkaConsumer          -> экземпляр из kafka-clients
 *   3. Внутренние компоненты         -> Fetcher, ConsumerCoordinator,
 *                                       Heartbeat-поток, NetworkClient,
 *                                       SubscriptionState, OffsetCommit
 *   4. Kafka Broker                  -> лидер партиции отдаёт FetchResponse
 */
public class ConsumerLayersDemo {

    // ------------------------------------------------------------------
    // СЛОЙ 1. БИЗНЕС-ЛОГИКА (ваш код)
    // ------------------------------------------------------------------
    public static void main(String[] args) {

        // ------------------------------------------------------------------
        // СЛОЙ 2. СОЗДАНИЕ ОБЪЕКТА-ПОТРЕБИТЕЛЯ (KafkaConsumer)
        // ------------------------------------------------------------------
        Properties props = new Properties();

        // Bootstrap-серверы: только для получения метаданных кластера.
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                  "broker1:9092,broker2:9092,broker3:9092");

        // Идентификатор группы. Ключевое отличие consumer от producer:
        // именно group.id определяет, как партиции делятся между
        // потребителями. Внутри одной группы партиция читается ровно одним
        // consumer'ом.
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "orders-group-1");

        // Идентификатор клиента — видно в логах и метриках.
        props.put(ConsumerConfig.CLIENT_ID_CONFIG, "demo-consumer-1");

        // Десериализаторы: byte[] -> Java-объекты.
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                  StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                  StringDeserializer.class.getName());

        // Откуда начинать, если для группы нет сохранённого offset'а:
        //   earliest — с начала лога
        //   latest   — только новые сообщения
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        // Автокоммит offset'а. Для демонстрации выключаем и коммитим вручную —
        // так безопаснее: вы контролируете момент фиксации прогресса.
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);

        // Максимум записей, которое poll() вернёт за один вызов.
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 500);

        // Максимальная пауза между poll() до того, как consumer будет
        // исключён из группы (защита от "зависших" обработчиков).
        props.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, 300_000);

        // Стратегия распределения партиций между consumer'ами группы.
        // Варианты: RangeAssignor, RoundRobinAssignor,
        //           CooperativeStickyAssignor (рекомендуемый).
        props.put(ConsumerConfig.PARTITION_ASSIGNMENT_STRATEGY_CONFIG,
                  "org.apache.kafka.clients.consumer.CooperativeStickyAssignor");

        // ------------------------------------------------------------------
        // Слой 2 (продолжение): сам KafkaConsumer.
        // ------------------------------------------------------------------
        // ВАЖНО: KafkaConsumer НЕ потокобезопасен (в отличие от producer).
        // Один экземпляр = один поток. Также при создании стартует фоновый
        // Heartbeat-поток — это СЛОЙ 3.
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props);

        // Хук для корректной остановки из другого потока.
        final Thread mainThread = Thread.currentThread();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            // wakeup() заставит блокирующий poll() бросить WakeupException.
            consumer.wakeup();
            try {
                mainThread.join();
            } catch (InterruptedException ignored) { }
        }));

        try {
            // --------------------------------------------------------------
            // СЛОЙ 1/2. Подписка на топики.
            // --------------------------------------------------------------
            // subscribe() не читает данные, а лишь сообщает координатору,
            // какие топики нас интересуют. Реальная привязка партиций
            // произойдёт после первого poll() во время rebalance.
            consumer.subscribe(Collections.singletonList("orders"));

            // --------------------------------------------------------------
            // СЛОЙ 1. Основной poll-цикл.
            // --------------------------------------------------------------
            while (true) {
                // poll() — сердце consumer'а. Он:
                //   1) при необходимости запускает join group / sync group
                //      (rebalance) через ConsumerCoordinator;
                //   2) отправляет FetchRequest лидерам партиций;
                //   3) возвращает доступные записи.
                // Если записей нет — poll() блокируется до timeout.
                ConsumerRecords<String, String> records =
                        consumer.poll(Duration.ofMillis(500));

                // ----------------------------------------------------------
                // СЛОЙ 1. Обработка записей.
                // ----------------------------------------------------------
                for (ConsumerRecord<String, String> record : records) {
                    System.out.printf(
                            "GOT -> topic=%s partition=%d offset=%d key=%s value=%s%n",
                            record.topic(),
                            record.partition(),
                            record.offset(),
                            record.key(),
                            record.value());

                    // Здесь ваша бизнес-логика: сохранить в БД,
                    // отправить в другой сервис и т.п.
                }

                // ----------------------------------------------------------
                // СЛОЙ 1/2. Коммит offset'ов.
                // ----------------------------------------------------------
                // commitSync() блокирует поток, пока OffsetCommitRequest
                // не уйдёт координатору группы и не вернётся ack.
                //
                // Коммитим ПОСЛЕ успешной обработки — тогда при падении
                // мы перечитаем необработанные сообщения (at-least-once).
                if (!records.isEmpty()) {
                    consumer.commitSync();
                }
            }

        } catch (WakeupException e) {
            // Штатное завершение через shutdown hook.
            System.out.println("Consumer is shutting down...");
        } finally {
            // close() корректно выходит из группы (LeaveGroup),
            // освобождает партиции и останавливает Heartbeat-поток.
            consumer.close();
        }
    }
}

/*
Слой 1 — «ваш код»
    subscribe(...) — какие топики читать.
    while(true) { poll(); обработать; commit(); } — главный паттерн consumer’а. Без постоянного вызова poll() consumer «выпадет» из группы по max.poll.interval.ms.
    Обработка ConsumerRecord: бизнес-логика.
    commitSync() / commitAsync() — фиксация прогресса.
    close() — корректный выход из группы.

Слой 2 — объект KafkaConsumer
    Экземпляр из kafka-clients.
    Не потокобезопасен: используйте его в одном потоке.
    Хранит:
    SubscriptionState — какие топики/партиции мы читаем;
    ConsumerCoordinator — связь с координатором группы;
    Fetcher — механику запросов к брокерам;
    локальный кэш метаданных и offset’ов.

Слой 3 — внутренние компоненты (не видны в коде, но работают)
    ConsumerCoordinator — отвечает за:
    JoinGroup / SyncGroup (rebalance),
    heartbeat’ы координатору группы,
    коммиты offset’ов.
    Heartbeat-поток — фоновый поток, который каждые heartbeat.interval.ms шлёт «я жив» координатору группы. Если пропустит session.timeout.ms — consumer исключается из группы, и запускается rebalance.
    Fetcher — формирует FetchRequest каждому лидеру партиции, который закреплён за нашим consumer’ом, и складывает полученные записи в очередь.
    NetworkClient — TCP-соединения.
    OffsetCommit — механизм сохранения прогресса в служебный топик __consumer_offsets.

Слой 4 — брокеры
    Два разных брокера в роли:
    Лидеры партиций — отдают FetchResponse с данными.
    Координатор группы — один из брокеров, выбранный по хешу group.id. Отвечает за rebalance, heartbeat’ы и коммиты offset’ов. Это не тот же самый брокер, что лидер партиции, — это отдельная роль.
*/

//-------------------------------------------- Закончилась пара Producer + Consumer --------------------------------------------


//-------------------------------------------- Пример кода на Java: ручной коммит с обработкой ошибок

package com.example.kafka;

import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.time.Duration;
import java.util.*;

public class OffsetDemo {

    public static void main(String[] args) {
        Properties props = new Properties();
        props.put("bootstrap.servers", "localhost:9092");
        props.put("group.id", "offset-demo-group");
        props.put("key.deserializer", StringDeserializer.class.getName());
        props.put("value.deserializer", StringDeserializer.class.getName());

        // Отключаем авто-коммит — управляем смещениями вручную
        props.put("enable.auto.commit", "false");

        // Если закоммиченного смещения нет — читаем с начала
        props.put("auto.offset.reset", "earliest");

        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props);
        consumer.subscribe(Collections.singletonList("orders"));

        try {
            while (true) {
                ConsumerRecords<String, String> records =
                        consumer.poll(Duration.ofMillis(500));

                // Обрабатываем сообщения
                for (ConsumerRecord<String, String> record : records) {
                    System.out.printf("offset=%d key=%s value=%s%n",
                            record.offset(), record.key(), record.value());
                    // ... бизнес-логика ...
                }

                // Синхронный коммит после обработки батча.
                // Коммитим "next offset" — consumer сам его вычислит.
                if (!records.isEmpty()) {
                    try {
                        consumer.commitSync();
                        System.out.println("Offsets committed successfully");
                    } catch (CommitFailedException e) {
                        // Rebalance отозвал партиции — коммит невозможен.
                        // Обработанные сообщения будут перечитаны новым владельцем.
                        System.err.println("Commit failed during rebalance: "
                                + e.getMessage());
                    }
                }
            }
        } finally {
            // При закрытии — финальный синхронный коммит
            try {
                consumer.commitSync();
            } finally {
                consumer.close();
            }
        }
    }
}


// Пример коммита в обработчике onPartitionsRevoked

consumer.subscribe(Collections.singletonList("orders"),
        new ConsumerRebalanceListener() {

            @Override
            public void onPartitionsRevoked(
                    Collection<TopicPartition> partitions) {
                // Партиции отзываются — коммитим то, что успели обработать
                consumer.commitSync();
                System.out.println("Committed before revoke: " + partitions);
            }

            @Override
            public void onPartitionsAssigned(
                    Collection<TopicPartition> partitions) {
                System.out.println("Assigned: " + partitions);
            }
        });


// Асинхронный коммит с callback

consumer.commitAsync((offsets, exception) -> {
    if (exception != null) {
        System.err.println("Async commit failed: " + exception.getMessage());
        // Можно записать в лог, но НЕ делать ретрай здесь —
        // следующий poll() сам попробует снова.
    } else {
        System.out.println("Async committed: " + offsets);
    }
});


// -------------------------------------------------------------------------------

// RecordMetadata — это объект, который Kafka возвращает producer'у после успешной записи сообщения на брокер. Он содержит информацию о том, куда именно легло сообщение и какое место оно заняло в логе.

public class RecordMetadata {
    String topic();        // имя топика
    int partition();       // номер партиции, куда попало сообщение
    long offset();         // смещение (позиция) записи в логе партиции
    long timestamp();      // время записи (epoch millis)
    int serializedKeySize();    // размер ключа в байтах (-1 если ключа нет)
    int serializedValueSize();  // размер значения в байтах
}

// RecordMetadata не существует до успешной отправки. Он приходит двумя путями:
// Синхронно — через Future.get():

// java
RecordMetadata meta = producer.send(record).get(); // блокирует поток
System.out.println("partition=" + meta.partition()
                 + " offset=" + meta.offset());


// Асинхронно — через Callback:

// java
producer.send(record, (metadata, exception) -> {
    if (exception == null) {
        System.out.println("partition=" + metadata.partition()
                         + " offset=" + metadata.offset());
    }
});

// Если произошла ошибка, вместо RecordMetadata приходит exception (в callback) или ExecutionException (при .get()). RecordMetadata в этом случае не создаётся.

try {
    RecordMetadata meta = producer.send(record).get();
} catch (ExecutionException e) {
    // Ошибка: RecordMetadata нет, есть причина
    Throwable cause = e.getCause(); // например, TimeoutException
}
