package com.sangyunpark99.securitiesserver.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class TradeNotificationListener {

    private final NotificationEmitters notificationEmitters;

    @TransactionalEventListener
    public void notify(TradeNotification notification) {
        notificationEmitters.send(notification.userId(), "trade", notification);
    }
}
