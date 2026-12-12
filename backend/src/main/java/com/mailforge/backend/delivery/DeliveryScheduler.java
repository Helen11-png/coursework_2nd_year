package com.mailforge.backend.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Фоновый цикл отправщика (dispatcher): раз в несколько секунд запускает кампании, чьё время пришло,
 * и обрабатывает очередь. В тестах отключается свойством app.scheduler.enabled=false.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class DeliveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(DeliveryScheduler.class);

    private final DeliveryService delivery;

    public DeliveryScheduler(DeliveryService delivery) {
        this.delivery = delivery;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.delay-ms:3000}")
    public void tick() {
        try {
            delivery.launchDueCampaigns();
            for (int i = 0; i < 20 && delivery.processBatch() > 0; i++) {
                // обрабатываем порции, пока в очереди есть готовые письма
            }
        } catch (RuntimeException e) {
            log.error("Ошибка в цикле отправки", e);
        }
    }
}
