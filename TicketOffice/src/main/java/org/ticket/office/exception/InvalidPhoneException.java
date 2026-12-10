package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: телефон не в формате +7XXXXXXXXXX или 8XXXXXXXXXX.
 */
@StandardException
public class InvalidPhoneException extends RuntimeException {
}
