package org.ticket.office.billing;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ticket.office.exception.DuplicateTicketException;
import org.ticket.office.exception.InsufficientFundsException;
import org.ticket.office.exception.InvalidEmailException;
import org.ticket.office.exception.TicketNotFoundException;
import org.ticket.office.model.ConcertTicket;
import org.ticket.office.repository.TicketRepository;
import org.ticket.office.service.NotificationService;
import org.ticket.office.service.impl.EmailNotification;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Касса (аналог Billing). Сама данные больше не хранит: всё читает и пишет через TicketRepository.
 * Обе зависимости приходят через конструктор (Dependency Injection), его генерирует Lombok.
 */
@RequiredArgsConstructor
public class TicketOffice {

    @NonNull
    private final NotificationService notificationService;

    @NonNull
    private final TicketRepository repository;

    // ======================= Регистрация и поиск =======================

    /**
     * Проверяет email и дубликат, затем делегирует сохранение репозиторию.
     * Билет к этому моменту уже прошёл все проверки конструктора, поэтому некорректные данные в БД не попадут.
     */
    public void registerTicket(String email, ConcertTicket ticket) throws DuplicateTicketException {
        if (ticket == null) {
            throw new IllegalArgumentException("Нельзя зарегистрировать пустой билет (null)!");
        }
        String key = normalizeEmail(email);
        if (repository.existsByEmail(key)) {
            throw new DuplicateTicketException("Покупатель с email " + key + " уже зарегистрирован!");
        }
        repository.save(key, ticket);
    }

    public ConcertTicket findByEmail(String email) throws TicketNotFoundException {
        String key = normalizeEmail(email);
        return repository.findByEmail(key)
                .orElseThrow(() -> new TicketNotFoundException(
                        "Покупатель с email " + key + " не зарегистрирован в TicketOffice!"));
    }

    public int getRegisteredCount() {
        return repository.count();
    }

    /**
     * Все покупатели: email -> билет. Нужен окну администратора, чтобы показать email в таблице.
     */
    public Map<String, ConcertTicket> findAllCustomers() {
        return repository.findAllByEmail();
    }

    public List<String> findUnpaidEmails(int limit) {
        return repository.findEmailsByPaid(false, limit);
    }

    public List<String> findEmails(int limit) {
        return repository.findEmails(limit);
    }

    // ======================= Оплата =======================

    /**
     * Поиск в БД -> расчёт -> проверка баланса -> запись оплаты в БД -> чек.
     */
    public void processPaymentByEmail(String email) throws TicketNotFoundException, InsufficientFundsException {
        String key = normalizeEmail(email);
        ConcertTicket ticket = findByEmail(key);
        if (ticket.isPaid()) {
            throw new IllegalStateException("Билет покупателя " + key + " уже оплачен!");
        }

        double price = ticket.calculateFinalPrice();
        if (ticket.getBalance() < price) {
            throw new InsufficientFundsException(String.format(
                    "У покупателя %s недостаточно средств: нужно %.2f руб., на счёте %.2f руб.",
                    ticket.getOwnerName(), price, ticket.getBalance()));
        }

        ticket.debit(price);
        ticket.setPaid(true);
        repository.updatePayment(key, ticket.getBalance(), true); // без этой строки оплата забылась бы при перезапуске

        String receipt = String.format("%s, оплата билета %s прошла успешно. Списано: %.2f руб.",
                ticket.getOwnerName(), ticket.getTicketInfo(), price);
        String recipient = notificationService.chooseRecipient(key, ticket.getPhone());
        notificationService.sendNotification(receipt, recipient);
    }

    /**
     * Пополнение счёта покупателя: новое значение баланса сразу сохраняется в БД.
     */
    public void topUpBalance(String email, double amount) throws TicketNotFoundException {
        String key = normalizeEmail(email);
        ConcertTicket ticket = findByEmail(key);
        ticket.topUp(amount);
        repository.updatePayment(key, ticket.getBalance(), ticket.isPaid());
    }

    // ======================= Аналитика: Stream API по данным из БД =======================

    public List<ConcertTicket> findVipClients(double minAmount) {
        return repository.findAll().stream()
                .filter(ticket -> ticket.calculateFinalPrice() > minAmount)
                .toList();
    }

    public double calculateTotalRevenue() {
        return round(repository.findAll().stream()
                .mapToDouble(ConcertTicket::calculateFinalPrice)
                .sum());
    }

    /**
     * Фактическая выручка — только оплаченные билеты. Раньше считалась статическими полями
     * и обнулялась при каждом запуске; теперь берётся из БД и переживает перезапуск.
     */
    public double calculatePaidRevenue() {
        return round(repository.findAll().stream()
                .filter(ConcertTicket::isPaid)
                .mapToDouble(ConcertTicket::calculateFinalPrice)
                .sum());
    }

    public long countPaid() {
        return repository.findAll().stream()
                .filter(ConcertTicket::isPaid)
                .count();
    }

    public long countByZone(String zoneType) {
        String zone = ConcertTicket.normalizeZone(zoneType);
        return repository.findAll().stream()
                .filter(ticket -> ticket.getZoneType().equals(zone))
                .count();
    }

    public Map<String, List<ConcertTicket>> groupByZone() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(ConcertTicket::getZoneType, TreeMap::new, Collectors.toList()));
    }

    public Map<String, Double> revenueByEvent() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(ConcertTicket::getEventName, TreeMap::new,
                        Collectors.summingDouble(ConcertTicket::calculateFinalPrice)));
    }

    public List<ConcertTicket> findTopExpensive(int limit) {
        return repository.findAll().stream()
                .sorted(Comparator.comparingDouble(ConcertTicket::calculateFinalPrice).reversed())
                .limit(limit)
                .toList();
    }

    public double calculateAverageCheck() {
        return round(repository.findAll().stream()
                .mapToDouble(ConcertTicket::calculateFinalPrice)
                .average()
                .orElse(0.0));
    }

    // ======================= Служебное =======================

    private static String normalizeEmail(String email) {
        if (email == null) {
            throw new InvalidEmailException("Email не указан!");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (!EmailNotification.EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new InvalidEmailException("Некорректный email '" + email + "': нужен символ @ и доменная зона (.ru, .com...)");
        }
        return normalized;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
