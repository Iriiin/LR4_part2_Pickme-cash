package org.ticket.office.controller;

import org.ticket.office.model.ConcertTicket;

/**
 * Строка таблицы: email хранится в БД как ключ, а не в самом билете, поэтому храним их парой.
 */
public record TicketRow(String email, ConcertTicket ticket) {
}
