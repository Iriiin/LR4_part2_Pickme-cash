package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Проверяемое: у промокода истёк срок действия.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class PromoCodeExpiredException extends Exception {
}
