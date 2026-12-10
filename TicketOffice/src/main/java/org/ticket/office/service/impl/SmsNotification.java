package org.ticket.office.service.impl;

import org.ticket.office.service.NotificationService;

import java.util.regex.Pattern;

/**
 * Уведомление через SMS.
 */
public class SmsNotification implements NotificationService {

    // +7 и 10 цифр, или 8 и 10 цифр
    private static final Pattern PHONE_PATTERN = Pattern.compile("^(\\+7|8)\\d{10}$");

    @Override
    public void sendNotification(String message, String recipient) {
        if (recipient == null || !PHONE_PATTERN.matcher(recipient).matches()) {
            throw new IllegalArgumentException("Невозможно отправить SMS: некорректный номер '" + recipient
                    + "' (ожидается +7XXXXXXXXXX или 8XXXXXXXXXX)");
        }
        System.out.println("[SMS] На номер " + recipient + " отправлено сообщение: " + message);
    }

    @Override
    public String chooseRecipient(String email, String phone) {
        return phone;
    }
}
