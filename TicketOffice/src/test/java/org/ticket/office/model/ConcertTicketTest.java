package org.ticket.office.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ticket.office.exception.InvalidPhoneException;
import org.ticket.office.exception.InvalidPromoCodeException;
import org.ticket.office.exception.InvalidTicketException;
import org.ticket.office.exception.PromoCodeExpiredException;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Тесты моделей: расчёт цены и проверки входных данных (без базы данных).
 */
class ConcertTicketTest {

    private static final String PHONE = "+79001234567";

    @Test
    @DisplayName("Цена физлица: тариф FanZone + 2 опции + промокод 10 %")
    void shouldCalculateIndividualPriceWithOptionsAndPromo() throws Exception {
        // Arrange: 2000 × 1.6 = 3200; опции 2500 + 1200 = 3700; итого 6900; скидка 10 % -> 6210
        IndividualTicket ticket = IndividualTicket.builder()
                .ownerName("Анна Смирнова")
                .phone(PHONE)
                .eventName("Рок-фестиваль 'Гром'")
                .baseCost(2000.0)
                .zoneType("FanZone")
                .build();
        ticket.addOption(FanZonePass.builder().code("MEET-GREET").name("Meet & Greet").cost(2500.0).build());
        ticket.addOption(FanZonePass.builder().code("MERCH").name("Памятный мерч").cost(1200.0).build());
        ticket.applyPromo(PromoCode.builder().code("ROCK10").discountPercent(10.0).build());

        // Act
        double price = ticket.calculateFinalPrice();

        // Assert
        assertEquals(6210.0, price, 0.01, "Цена должна учитывать тариф, обе опции и скидку 10 %");
    }

    @Test
    @DisplayName("Цена компании: VIP, 5 мест, опция умножается на каждое место")
    void shouldCalculateCorporatePricePerSeat() throws Exception {
        // Arrange: (3500 × 3.5 + 800) × 5 = 65250
        CorporateTicket ticket = CorporateTicket.builder()
                .ownerName("ООО Вектор")
                .phone(PHONE)
                .eventName("Джаз-вечер 'Blue Note'")
                .baseCost(3500.0)
                .zoneType("VIP")
                .seatsCount(5)
                .build();
        ticket.addOption(FanZonePass.builder().code("EARLY").name("Ранний вход").cost(800.0).build());

        // Act
        double price = ticket.calculateFinalPrice();

        // Assert
        assertEquals(65250.0, price, 0.01);
    }

    @Test
    @DisplayName("Исключение: отрицательная цена билета")
    void shouldThrowWhenBaseCostIsNegative() {
        // Arrange
        double invalidCost = -150.0;

        // Act & Assert
        assertThrows(InvalidTicketException.class,
                () -> new IndividualTicket("Пётр Иванов", PHONE, "Классика в парке", invalidCost, "DanceFloor"));
    }

    @Test
    @DisplayName("Телефон: «8 (912) 000-11-22» приводится к +79120001122, «12345» отклоняется")
    void shouldNormalizeAndValidatePhone() {
        // Arrange
        String messyPhone = "8 (912) 000-11-22";

        // Act
        IndividualTicket ticket = new IndividualTicket("Мария Ким", messyPhone, "Классика в парке", 1800.0, "DanceFloor");

        // Assert
        assertEquals("+79120001122", ticket.getPhone());
        assertThrows(InvalidPhoneException.class,
                () -> new IndividualTicket("Мария Ким", "12345", "Классика в парке", 1800.0, "DanceFloor"));
    }

    @Test
    @DisplayName("Промокод с истёкшим сроком не применяется")
    void shouldRejectExpiredPromoCode() {
        // Arrange
        IndividualTicket ticket = new IndividualTicket("Мария Ким", PHONE, "Классика в парке", 1800.0, "DanceFloor");
        PromoCode expired = PromoCode.builder()
                .code("SUMMER25")
                .discountPercent(25.0)
                .expirationDate(LocalDate.now().minusDays(1))
                .build();

        // Act & Assert
        assertThrows(PromoCodeExpiredException.class, () -> ticket.applyPromo(expired));
        assertNull(ticket.getAppliedPromo(), "Истёкший промокод не должен сохраниться в билете");
    }

    @Test
    @DisplayName("Промокод со скидкой больше 100 % не создаётся")
    void shouldRejectPromoCodeWithTooBigDiscount() {
        assertThrows(InvalidPromoCodeException.class,
                () -> PromoCode.builder().code("MEGA").discountPercent(150.0).build());
    }
}
