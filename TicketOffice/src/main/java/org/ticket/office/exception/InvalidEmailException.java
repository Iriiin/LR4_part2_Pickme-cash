package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: email без @ или доменной зоны.
 * Конструкторы (message), (cause), (message, cause) генерирует Lombok: @StandardException.
 */
@StandardException
public class InvalidEmailException extends RuntimeException {
}
