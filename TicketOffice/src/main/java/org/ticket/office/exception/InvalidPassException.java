package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: некорректная опция (код с пробелами, пустое название, неверная стоимость).
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class InvalidPassException extends RuntimeException {
}
