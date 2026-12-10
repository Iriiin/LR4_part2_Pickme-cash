package org.ticket.office.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import org.ticket.office.exception.InvalidTicketException;

/**
 * Корпоративный заказ на несколько мест (аналог CorporateSubscription).
 */
@Getter
@ToString(callSuper = true)
public class CorporateTicket extends ConcertTicket {

    private final int seatsCount;

    @Builder
    public CorporateTicket(String ownerName, String phone, String eventName, double baseCost, String zoneType,
                           int seatsCount) {
        super(ownerName, phone, eventName, baseCost, zoneType);
        if (seatsCount < 1) {
            throw new InvalidTicketException("Количество мест должно быть не меньше 1! Передано: " + seatsCount);
        }
        this.seatsCount = seatsCount;
    }

    /**
     * (База × коэффициент + Σ опций) × количество мест. Промокоды компаниям не применяются.
     */
    @Override
    public double calculateFinalPrice() {
        return roundToTwoDecimals((getZonePrice() + sumOptionsCost()) * seatsCount);
    }

    @Override
    public void applyPromo(PromoCode promo) {
        throw new UnsupportedOperationException("Корпоративным клиентам промокоды не применяются!");
    }

    @Override
    public void restorePromo(PromoCode promo) {
        if (promo != null) {
            throw new UnsupportedOperationException("Корпоративным клиентам промокоды не применяются!");
        }
    }

    @Override
    public String getTicketInfo() {
        return super.getTicketInfo() + ", мест: " + seatsCount;
    }
}
