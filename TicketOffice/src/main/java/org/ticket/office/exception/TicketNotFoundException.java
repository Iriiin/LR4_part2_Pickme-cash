package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Проверяемое: email не зарегистрирован в базе кассы.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class TicketNotFoundException extends Exception {
}
