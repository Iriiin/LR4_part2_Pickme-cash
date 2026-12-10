package org.ticket.office.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import org.ticket.office.exception.InvalidPassException;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Дополнительная услуга к билету (аналог Option): «Meet &amp; Greet», «Памятный мерч», «Fast Track».
 * Геттеры и toString генерирует Lombok, конструктор с проверками оставлен вручную.
 */
@Getter
@ToString
public class FanZonePass {

    public static final double MAX_COST = 50_000.0;

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9-]{3,20}$");
    private static final Pattern BLANK_PATTERN = Pattern.compile("^\\s*$");

    private final String code;
    private final String name;
    private final double cost;
    private final LocalDate expirationDate; // null — бессрочная опция

    public FanZonePass(String code, String name, double cost) {
        this(code, name, cost, null);
    }

    /**
     * @Builder на конструкторе: FanZonePass.builder()...build() вызывает этот конструктор,
     * поэтому проверки не обойти.
     */
    @Builder
    public FanZonePass(String code, String name, double cost, LocalDate expirationDate) {
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            throw new InvalidPassException("Некорректный код опции '" + code
                    + "': допустимы 3–20 символов A-Z, 0-9 и дефис, без пробелов");
        }
        if (name == null || BLANK_PATTERN.matcher(name).matches()) {
            throw new InvalidPassException("Название опции " + code + " не может быть пустым");
        }
        if (cost < 0 || cost > MAX_COST) {
            throw new InvalidPassException("Стоимость опции " + code + " должна быть от 0 до "
                    + MAX_COST + " руб. Передано: " + cost);
        }
        this.code = code;
        this.name = name;
        this.cost = cost;
        this.expirationDate = expirationDate;
    }

    public boolean isExpired(LocalDate today) {
        return expirationDate != null && expirationDate.isBefore(today);
    }
}
