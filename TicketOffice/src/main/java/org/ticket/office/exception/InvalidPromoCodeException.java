package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: некорректный промокод (код с пробелами, скидка вне диапазона 1–100 %).
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class InvalidPromoCodeException extends RuntimeException {
}
