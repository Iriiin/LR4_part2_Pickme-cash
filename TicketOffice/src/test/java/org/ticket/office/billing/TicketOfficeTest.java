package org.ticket.office.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ticket.office.exception.DuplicateTicketException;
import org.ticket.office.exception.InsufficientFundsException;
import org.ticket.office.exception.InvalidEmailException;
import org.ticket.office.exception.TicketNotFoundException;
import org.ticket.office.model.ConcertTicket;
import org.ticket.office.model.CorporateTicket;
import org.ticket.office.model.FanZonePass;
import org.ticket.office.model.IndividualTicket;
import org.ticket.office.repository.TicketRepository;
import org.ticket.office.service.impl.EmailNotification;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты кассы: теперь касса работает через репозиторий, поэтому под ней настоящая H2 в памяти.
 */
class TicketOfficeTest {

    private static final String PHONE = "+79001234567";

    private TicketOffice office;

    @BeforeEach
    void setUp() {
        // У каждого теста своя пустая база в памяти: тесты не мешают друг другу и не трогают файл ./data
        String url = "jdbc:h2:mem:office_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        TicketRepository repository = new TicketRepository(url, "sa", "");
        repository.initDatabase();
        office = new TicketOffice(new EmailNotification(), repository);
    }

    private static IndividualTicket ticket(String name, String event, double cost, String zone) {
        return new IndividualTicket(name, PHONE, event, cost, zone);
    }

    @Test
    @DisplayName("Исключение: оплата несуществующего email")
    void shouldThrowWhenEmailNotFound() {
        assertThrows(TicketNotFoundException.class, () -> office.processPaymentByEmail("ghost@mail.ru"));
    }

    @Test
    @DisplayName("Stream API: в VIP попадают только билеты дороже порога")
    void shouldFindOnlyVipClientsAboveThreshold() throws Exception {
        // Arrange: 1800, 12250 и (2000 × 1.6) × 3 = 9600
        office.registerTicket("oleg@yandex.ru", ticket("Олег Петров", "Классика в парке", 1800.0, "DanceFloor"));
        office.registerTicket("anna@mail.ru", ticket("Анна Смирнова", "Джаз-вечер 'Blue Note'", 3500.0, "VIP"));
        office.registerTicket("hr@vector.com",
                new CorporateTicket("ООО Вектор", PHONE, "Рок-фестиваль 'Гром'", 2000.0, "FanZone", 3));

        // Act
        List<ConcertTicket> result = office.findVipClients(5000.0);

        // Assert: объекты прочитаны из БД заново, поэтому сравниваем по имени
        assertEquals(2, result.size(), "Дороже 5000 руб. ровно два заказа");
        assertTrue(result.stream().anyMatch(t -> t.getOwnerName().equals("Анна Смирнова")));
        assertTrue(result.stream().anyMatch(t -> t.getOwnerName().equals("ООО Вектор")));
        assertFalse(result.stream().anyMatch(t -> t.getOwnerName().equals("Олег Петров")),
                "Билет за 1800 руб. не должен попасть в VIP");
    }

    @Test
    @DisplayName("Stream API: общая выручка равна сумме всех чеков из БД")
    void shouldCalculateTotalRevenue() throws Exception {
        // Arrange: 1800 + (2500 + 500) + 2000 × 1.6 = 8000
        ConcertTicket second = ticket("Клиент 2", "Поп-концерт 'Звёзды FM'", 2500.0, "DanceFloor");
        second.addOption(new FanZonePass("FAST-TRACK", "Проход без очереди", 500.0));
        office.registerTicket("a@test.ru", ticket("Клиент 1", "Классика в парке", 1800.0, "DanceFloor"));
        office.registerTicket("b@test.ru", second);
        office.registerTicket("c@test.ru", ticket("Клиент 3", "Рок-фестиваль 'Гром'", 2000.0, "FanZone"));

        // Act
        double total = office.calculateTotalRevenue();

        // Assert
        assertEquals(8000.0, total, 0.01);
    }

    @Test
    @DisplayName("Stream API: группировка и подсчёт по тарифам")
    void shouldGroupAndCountByZone() throws Exception {
        // Arrange
        office.registerTicket("a@test.ru", ticket("А", "Классика в парке", 1800.0, "VIP"));
        office.registerTicket("b@test.ru", ticket("Б", "Классика в парке", 1800.0, "vip-ложа"));
        office.registerTicket("c@test.ru", ticket("В", "Классика в парке", 1800.0, "Танцпол"));

        // Act
        Map<String, List<ConcertTicket>> groups = office.groupByZone();

        // Assert
        assertEquals(2, groups.size());
        assertEquals(2, groups.get("VIP").size());
        assertEquals(1, groups.get("DanceFloor").size());
        assertEquals(2, office.countByZone("VIP"));
    }

    @Test
    @DisplayName("Повторный email в другом регистре — DuplicateTicketException, запись не затёрта")
    void shouldRejectDuplicateEmailIgnoringCase() throws Exception {
        // Arrange
        office.registerTicket("anna@mail.ru", ticket("Анна", "Классика в парке", 1800.0, "DanceFloor"));

        // Act & Assert
        assertThrows(DuplicateTicketException.class, () -> office.registerTicket("  ANNA@Mail.RU ",
                ticket("Анна-двойник", "Классика в парке", 1800.0, "DanceFloor")));
        assertEquals(1, office.getRegisteredCount());
        assertEquals("Анна", office.findByEmail("anna@mail.ru").getOwnerName());
    }

    @Test
    @DisplayName("Некорректный email — исключение, в БД ничего не записано")
    void shouldNotSaveTicketWithInvalidEmail() {
        assertThrows(InvalidEmailException.class, () -> office.registerTicket("user.mail.ru",
                ticket("Иван Орлов", "Классика в парке", 1800.0, "DanceFloor")));
        assertEquals(0, office.getRegisteredCount());
    }

    @Test
    @DisplayName("При нехватке денег оплата не сохраняется в БД")
    void shouldNotDebitWhenFundsAreInsufficient() throws Exception {
        // Arrange: билет 4100 руб., на счёте 3000
        ConcertTicket ticket = ticket("Олег Петров", "Классика в парке", 1800.0, "DanceFloor");
        ticket.addOption(new FanZonePass("EARLY", "Ранний вход", 800.0));
        ticket.addOption(new FanZonePass("PHOTO", "Фото-зона Premium", 1500.0));
        ticket.topUp(3000.0);
        office.registerTicket("oleg@yandex.ru", ticket);

        // Act & Assert
        assertThrows(InsufficientFundsException.class, () -> office.processPaymentByEmail("oleg@yandex.ru"));
        ConcertTicket fromDb = office.findByEmail("oleg@yandex.ru");
        assertEquals(3000.0, fromDb.getBalance(), 0.01, "Баланс в БД не должен измениться");
        assertFalse(fromDb.isPaid(), "Билет в БД не должен стать оплаченным");
    }

    @Test
    @DisplayName("Для таблицы окна: findAllCustomers возвращает email и билеты по алфавиту")
    void shouldReturnCustomersWithEmailsSorted() throws Exception {
        // Arrange
        office.registerTicket("zoe@mail.ru", ticket("Зоя", "Классика в парке", 1800.0, "DanceFloor"));
        office.registerTicket("anna@mail.ru", ticket("Анна", "Классика в парке", 1800.0, "VIP"));

        // Act
        Map<String, ConcertTicket> customers = office.findAllCustomers();

        // Assert
        assertEquals(List.of("anna@mail.ru", "zoe@mail.ru"), List.copyOf(customers.keySet()));
        assertEquals("Анна", customers.get("anna@mail.ru").getOwnerName());
    }

    @Test
    @DisplayName("Пополнение счёта сохраняется в БД и позволяет провести оплату")
    void shouldTopUpBalanceAndThenPay() throws Exception {
        // Arrange: билет 1800 руб., на счёте 0
        office.registerTicket("oleg@yandex.ru", ticket("Олег Петров", "Классика в парке", 1800.0, "DanceFloor"));
        assertThrows(InsufficientFundsException.class, () -> office.processPaymentByEmail("oleg@yandex.ru"));

        // Act
        office.topUpBalance("oleg@yandex.ru", 2000.0);
        office.processPaymentByEmail("oleg@yandex.ru");

        // Assert
        ConcertTicket fromDb = office.findByEmail("oleg@yandex.ru");
        assertTrue(fromDb.isPaid());
        assertEquals(200.0, fromDb.getBalance(), 0.01);
    }
}
