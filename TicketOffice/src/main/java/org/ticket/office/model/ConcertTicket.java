package org.ticket.office.model;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.ticket.office.exception.InvalidPhoneException;
import org.ticket.office.exception.InvalidTicketException;
import org.ticket.office.exception.PassExpiredException;
import org.ticket.office.exception.PromoCodeExpiredException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Абстрактный билет на концерт (аналог Subscription).
 * Геттеры, сеттер и toString генерирует Lombok; вручную остались только проверки и бизнес-логика.
 */
@Getter
@ToString
public abstract class ConcertTicket {

    public static final String DANCE_FLOOR = "DanceFloor";
    public static final String FAN_ZONE = "FanZone";
    public static final String VIP = "VIP";

    private static final Pattern BLANK_PATTERN = Pattern.compile("^\\s*$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^(\\+7|8)\\d{10}$");

    private final String ownerName;
    private final String phone;   // всегда в виде +7XXXXXXXXXX
    private final String eventName;
    private final double baseCost;
    private final String zoneType; // всегда в каноническом виде: DanceFloor, FanZone или VIP

    @Getter(AccessLevel.NONE) // наружу отдаём только неизменяемую копию — см. getAppliedOptions()
    private final List<FanZonePass> appliedOptions = new ArrayList<>();

    private PromoCode appliedPromo;
    private double balance;

    @Setter
    private boolean paid; // касса ставит true после успешной оплаты

    protected ConcertTicket(String ownerName, String phone, String eventName, double baseCost, String zoneType) {
        if (ownerName == null || BLANK_PATTERN.matcher(ownerName).matches()) {
            throw new InvalidTicketException("Имя покупателя не может быть пустым!");
        }
        this.phone = normalizePhone(phone);
        if (eventName == null || BLANK_PATTERN.matcher(eventName).matches()) {
            throw new InvalidTicketException("Название концерта не может быть пустым!");
        }
        if (baseCost <= 0) {
            throw new InvalidTicketException("Базовая цена билета должна быть больше нуля! Передано: " + baseCost);
        }
        this.ownerName = ownerName.trim();
        this.eventName = eventName.trim();
        this.baseCost = baseCost;
        this.zoneType = normalizeZone(zoneType);
    }

    /**
     * Убирает пробелы, скобки и дефисы и приводит номер к виду +7XXXXXXXXXX.
     * «8 (912) 000-11-22» -> «+79120001122».
     */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            throw new InvalidPhoneException("Телефон не указан!");
        }
        String digits = phone.replaceAll("[\\s()-]", "");
        if (!PHONE_PATTERN.matcher(digits).matches()) {
            throw new InvalidPhoneException("Некорректный телефон '" + phone
                    + "': ожидается +7XXXXXXXXXX или 8XXXXXXXXXX");
        }
        return digits.startsWith("8") ? "+7" + digits.substring(1) : digits;
    }

    /**
     * Приводит тариф к одному виду: «фан-зона», «FANZONE», «FanZone» -> FanZone.
     */
    public static String normalizeZone(String zoneType) {
        if (zoneType == null) {
            throw new InvalidTicketException("Тариф не указан!");
        }
        return switch (zoneType.trim().toUpperCase(Locale.ROOT)) {
            case "DANCEFLOOR", "ТАНЦПОЛ" -> DANCE_FLOOR;
            case "FANZONE", "ФАН-ЗОНА" -> FAN_ZONE;
            case "VIP", "VIP-ЛОЖА" -> VIP;
            default -> {
                String message = "Неизвестный тариф '" + zoneType + "'. Допустимо: DanceFloor, FanZone, VIP";
                throw new InvalidTicketException(message);
            }
        };
    }

    protected double getZoneMultiplier() {
        return switch (zoneType) {
            case FAN_ZONE -> 1.6;
            case VIP -> 3.5;
            default -> 1.0;
        };
    }

    // ---------- Опции ----------

    public void addOption(FanZonePass option) throws PassExpiredException {
        if (option == null) {
            throw new IllegalArgumentException("Нельзя добавить пустую опцию (null)!");
        }
        if (option.isExpired(LocalDate.now())) {
            throw new PassExpiredException("Опция '" + option.getName() + "' (" + option.getCode()
                    + ") недействительна: срок истёк " + option.getExpirationDate());
        }
        appliedOptions.add(option);
    }

    /**
     * Восстановление опции, прочитанной из БД. Срок не проверяется: опция была действительна
     * в момент покупки, и цена билета не должна меняться только из-за того, что прошло время.
     */
    public void restoreOption(FanZonePass option) {
        if (option == null) {
            throw new IllegalArgumentException("Нельзя добавить пустую опцию (null)!");
        }
        appliedOptions.add(option);
    }

    public List<FanZonePass> getAppliedOptions() {
        return Collections.unmodifiableList(appliedOptions);
    }

    /**
     * Сумма всех опций — теперь через Stream API и ссылку на метод.
     */
    protected double sumOptionsCost() {
        return appliedOptions.stream()
                .mapToDouble(FanZonePass::getCost)
                .sum();
    }

    // ---------- Промокод ----------

    public void applyPromo(PromoCode promo) throws PromoCodeExpiredException {
        if (promo == null) {
            throw new IllegalArgumentException("Промокод не может быть null!");
        }
        if (promo.isExpired(LocalDate.now())) {
            throw new PromoCodeExpiredException("Промокод " + promo.getCode()
                    + " недействителен: срок истёк " + promo.getExpirationDate());
        }
        this.appliedPromo = promo;
    }

    /**
     * Восстановление промокода из БД — без проверки срока, по той же причине, что restoreOption.
     */
    public void restorePromo(PromoCode promo) {
        this.appliedPromo = promo;
    }

    // ---------- Счёт покупателя ----------

    public void topUp(double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Сумма пополнения должна быть больше нуля! Передано: " + amount);
        }
        balance += amount;
    }

    public void debit(double amount) {
        if (amount <= 0 || amount > balance) {
            throw new IllegalArgumentException("Невозможно списать " + amount + " руб. при балансе " + balance);
        }
        balance -= amount;
    }

    // ---------- Расчёт цены ----------

    protected double getZonePrice() {
        return baseCost * getZoneMultiplier();
    }

    protected static double roundToTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public abstract double calculateFinalPrice();

    public String getTicketInfo() {
        return "«" + eventName + "», тариф " + zoneType + ", опций: " + appliedOptions.size();
    }
}
