package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Проверяемое: у дополнительной опции истёк срок действия.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class PassExpiredException extends Exception {
}
