package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Проверяемое: на счёте покупателя не хватает денег.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class InsufficientFundsException extends Exception {
}
