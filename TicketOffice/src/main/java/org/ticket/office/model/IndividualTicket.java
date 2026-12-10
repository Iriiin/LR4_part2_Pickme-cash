package org.ticket.office.model;

import lombok.Builder;
import lombok.ToString;

/**
 * Билет физического лица (аналог UserSubscription).
 */
@ToString(callSuper = true)
public class IndividualTicket extends ConcertTicket {

    /**
     * IndividualTicket.builder().ownerName(...).phone(...).eventName(...).baseCost(...).zoneType(...).build()
     */
    @Builder
    public IndividualTicket(String ownerName, String phone, String eventName, double baseCost, String zoneType) {
        super(ownerName, phone, eventName, baseCost, zoneType);
    }

    /**
     * (База × коэффициент тарифа + Σ опций) × (1 − скидка промокода).
     */
    @Override
    public double calculateFinalPrice() {
        double total = getZonePrice() + sumOptionsCost();
        if (getAppliedPromo() != null) {
            total *= 1.0 - getAppliedPromo().getDiscountPercent() / 100.0;
        }
        return roundToTwoDecimals(total);
    }
}
