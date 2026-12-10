package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: некорректные данные билета (цена &lt;= 0, пустое имя, неизвестный тариф, мест &lt; 1).
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class InvalidTicketException extends RuntimeException {
}
