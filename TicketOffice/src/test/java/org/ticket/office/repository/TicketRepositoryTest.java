package org.ticket.office.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ticket.office.billing.TicketOffice;
import org.ticket.office.model.ConcertTicket;
import org.ticket.office.model.CorporateTicket;
import org.ticket.office.model.FanZonePass;
import org.ticket.office.model.IndividualTicket;
import org.ticket.office.model.PromoCode;
import org.ticket.office.service.impl.EmailNotification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Интеграционные тесты репозитория на H2 в памяти (jdbc:h2:mem:...).
 */
class TicketRepositoryTest {

    private TicketRepository repository;

    @BeforeEach
    void setUp() {
        // Режим in-memory: база живёт в оперативной памяти, пока жив процесс (DB_CLOSE_DELAY=-1).
        // Случайное имя — у каждого теста своя чистая база.
        String url = "jdbc:h2:mem:testdb_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        repository = new TicketRepository(url, "sa", "");
        repository.initDatabase();
    }

    @Test
    @DisplayName("Save & Load: билет физлица с 2 опциями и промокодом читается с той же ценой")
    void shouldSaveAndLoadIndividualTicketWithOptionsAndPromo() throws Exception {
        // Arrange
        IndividualTicket original = IndividualTicket.builder()
                .ownerName("Анна Смирнова")
                .phone("8 (912) 000-11-22")
                .eventName("Рок-фестиваль 'Гром'")
                .baseCost(2000.0)
                .zoneType("FanZone")
                .build();
        original.addOption(new FanZonePass("MEET-GREET", "Meet & Greet с артистом", 2500.0));
        original.addOption(new FanZonePass("MERCH", "Памятный мерч", 1200.0));
        original.applyPromo(new PromoCode("ROCK10", 10.0, null));
        double expectedPrice = original.calculateFinalPrice(); // 6210.00

        // Act
        repository.save("anna@mail.ru", original);
        ConcertTicket loaded = repository.findByEmail("anna@mail.ru").orElseThrow();

        // Assert
        assertInstanceOf(IndividualTicket.class, loaded, "Должен восстановиться нужный наследник");
        assertEquals("Анна Смирнова", loaded.getOwnerName());
        assertEquals("+79120001122", loaded.getPhone(), "Телефон хранится в БД в едином формате");
        assertEquals(2, loaded.getAppliedOptions().size(), "Обе опции должны прочитаться из второй таблицы");
        assertNotNull(loaded.getAppliedPromo(), "Промокод должен восстановиться");
        assertEquals(expectedPrice, loaded.calculateFinalPrice(), 0.01, "Цена после загрузки должна совпасть");
    }

    @Test
    @DisplayName("Save & Load: корпоративный билет сохраняет число мест и цену")
    void shouldSaveAndLoadCorporateTicket() throws Exception {
        // Arrange: (3500 × 3.5 + 800) × 5 = 65250
        CorporateTicket original = new CorporateTicket("ООО Вектор", "+79001234567",
                "Джаз-вечер 'Blue Note'", 3500.0, "VIP", 5);
        original.addOption(new FanZonePass("EARLY", "Ранний вход", 800.0));

        // Act
        repository.save("hr@vector.com", original);
        ConcertTicket loaded = repository.findByEmail("hr@vector.com").orElseThrow();

        // Assert
        assertInstanceOf(CorporateTicket.class, loaded);
        assertEquals(5, ((CorporateTicket) loaded).getSeatsCount());
        assertEquals(65250.0, loaded.calculateFinalPrice(), 0.01);
    }

    @Test
    @DisplayName("Поиск отсутствующего email возвращает пустой Optional")
    void shouldReturnEmptyWhenEmailNotFound() {
        assertTrue(repository.findByEmail("ghost@mail.ru").isEmpty());
    }

    @Test
    @DisplayName("SQL-инъекция в email не срабатывает: PreparedStatement ищет строку буквально")
    void shouldNotBeVulnerableToSqlInjection() {
        // Arrange: в базе есть запись
        repository.save("anna@mail.ru",
                new IndividualTicket("Анна", "+79001234567", "Классика в парке", 1800.0, "DanceFloor"));
        String injection = "x' OR '1'='1";

        // Act
        Optional<ConcertTicket> result = repository.findByEmail(injection);

        // Assert: при склейке строк условие OR '1'='1' вернуло бы чужую запись
        assertTrue(result.isEmpty(), "Инъекция не должна находить чужие записи");
        assertEquals(1, repository.count(), "Таблица не должна пострадать");
    }

    @Test
    @DisplayName("Оплата сохраняется в БД: после повторного чтения билет оплачен, баланс уменьшен")
    void shouldPersistPayment() throws Exception {
        // Arrange: билет 1800 руб., на счёте 5000
        TicketOffice office = new TicketOffice(new EmailNotification(), repository);
        IndividualTicket ticket = new IndividualTicket("Олег Петров", "+79001234567",
                "Классика в парке", 1800.0, "DanceFloor");
        ticket.topUp(5000.0);
        office.registerTicket("oleg@yandex.ru", ticket);

        // Act
        office.processPaymentByEmail("oleg@yandex.ru");
        ConcertTicket reloaded = repository.findByEmail("oleg@yandex.ru").orElseThrow();

        // Assert
        assertTrue(reloaded.isPaid());
        assertEquals(3200.0, reloaded.getBalance(), 0.01);
        assertEquals(List.of(), repository.findEmailsByPaid(false, 10), "Неоплаченных не осталось");
    }

    @Test
    @DisplayName("findAll возвращает все билеты вместе с их опциями")
    void shouldFindAllTicketsWithOptions() throws Exception {
        // Arrange
        IndividualTicket first = new IndividualTicket("А", "+79001234567", "Классика в парке", 1800.0, "DanceFloor");
        first.addOption(new FanZonePass("EARLY", "Ранний вход", 800.0));
        first.addOption(new FanZonePass("PHOTO", "Фото-зона Premium", 1500.0));
        IndividualTicket second = new IndividualTicket("Б", "+79001234568", "Классика в парке", 1800.0, "DanceFloor");
        repository.save("a@test.ru", first);
        repository.save("b@test.ru", second);

        // Act
        List<ConcertTicket> all = repository.findAll();

        // Assert
        assertEquals(2, all.size());
        assertEquals(2, all.stream().mapToInt(t -> t.getAppliedOptions().size()).sum(), "Обе опции первого билета");
        assertFalse(all.get(1).isPaid());
    }
}
