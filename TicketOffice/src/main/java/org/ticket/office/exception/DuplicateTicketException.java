package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Проверяемое: email уже есть в базе кассы.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class DuplicateTicketException extends Exception {
}
