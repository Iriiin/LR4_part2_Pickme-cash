package org.ticket.office.service;

/**
 * Контракт сервиса уведомлений.
 */
public interface NotificationService {

    void sendNotification(String message, String recipient);

    /**
     * Какой контакт покупателя нужен этому способу доставки: email или телефон.
     * Касса не проверяет тип сервиса через instanceof — каждый сервис отвечает сам (полиморфизм).
     */
    String chooseRecipient(String email, String phone);
}
