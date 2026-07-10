package com.seatsure.notification;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@SpringBootApplication
public class NotificationApplication {
    private static final Logger log = LoggerFactory.getLogger(NotificationApplication.class);
    private static final Pattern EVENT_ID = Pattern.compile("\\\"eventId\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    final Set<String> seen = ConcurrentHashMap.newKeySet();

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }

    @KafkaListener(topics = {"booking-events", "payment-events"}, groupId = "notification-service")
    void consume(ConsumerRecord<String, String> record) {
        Matcher matcher = EVENT_ID.matcher(record.value());
        if (!matcher.find()) throw new IllegalArgumentException("Message has no eventId");
        String eventId = matcher.group(1);
        if (seen.add(eventId)) {
            log.info("Notification accepted: topic={}, key={}, eventId={}",
                    record.topic(), record.key(), eventId);
        } else {
            log.debug("Duplicate notification ignored: eventId={}", eventId);
        }
    }

    @Bean
    DefaultErrorHandler errors(KafkaTemplate<Object, Object> kafkaTemplate) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafkaTemplate),
                new FixedBackOff(1000, 3));
    }
}
