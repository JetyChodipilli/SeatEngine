package com.seatsure.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class NotificationApplicationTest {
    @Test
    void duplicateEventIsDeduplicated() {
        NotificationApplication app = new NotificationApplication();
        var record = new ConsumerRecord<String, String>("booking-events", 0, 0, "1",
                "{\"eventId\":\"evt-1\",\"type\":\"confirmed\"}");
        app.consume(record);
        app.consume(record);
        assertEquals(1, app.seen.size());
    }

    @Test
    void malformedEventFailsSoKafkaCanRouteItToDlt() {
        NotificationApplication app = new NotificationApplication();
        var record = new ConsumerRecord<String, String>("booking-events", 0, 0, "1", "bad-data");
        assertThrows(IllegalArgumentException.class, () -> app.consume(record));
    }
}
