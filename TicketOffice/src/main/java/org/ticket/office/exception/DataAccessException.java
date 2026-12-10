package org.ticket.office.exception;

import lombok.experimental.StandardException;

/**
 * Непроверяемое: техническая ошибка базы данных. Оборачивает SQLException,
 * чтобы классы billing и model ничего не знали о java.sql.
 */
@StandardException
public class DataAccessException extends RuntimeException {
}
