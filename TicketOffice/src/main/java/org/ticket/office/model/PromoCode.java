package org.ticket.office.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import org.ticket.office.exception.InvalidPromoCodeException;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Промокод на скидку в процентах. Применяется только к билетам физических лиц.
 */
@Getter
@ToString
public class PromoCode {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9]{3,15}$");

    private final String code;
    private final double discountPercent;
    private final LocalDate expirationDate; // null — бессрочный

    @Builder
    public PromoCode(String code, double discountPercent, LocalDate expirationDate) {
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            throw new InvalidPromoCodeException("Некорректный промокод '" + code
                    + "': допустимы 3–15 символов A-Z и 0-9, без пробелов");
        }
        if (discountPercent <= 0 || discountPercent > 100) {
            throw new InvalidPromoCodeException("Скидка промокода " + code
                    + " должна быть от 1 до 100 %. Передано: " + discountPercent);
        }
        this.code = code;
        this.discountPercent = discountPercent;
        this.expirationDate = expirationDate;
    }

    public boolean isExpired(LocalDate today) {
        return expirationDate != null && expirationDate.isBefore(today);
    }
}
