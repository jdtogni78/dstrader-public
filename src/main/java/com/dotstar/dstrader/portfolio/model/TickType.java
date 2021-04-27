package com.dotstar.dstrader.portfolio.model;

public enum TickType {
    BID_PRICE(1),
    ASK_PRICE(2),
    LAST_PRICE(4),
    HIGH_PRICE(6),
    LOW_PRICE(7),
    CLOSE_PRICE(9),
    OPEN_PRICE(14),

    DELAYED_BID_PRICE(66),
    DELAYED_ASK_PRICE(67),
    DELAYED_LAST_PRICE(68),
    DELAYED_HIGH_PRICE(72),
    DELAYED_LOW_PRICE(73),
    DELAYED_CLOSE_PRICE(75),
    DELAYED_OPEN_PRICE(76), // not available
    ;

    public final int field;

    private TickType(int field) {
        this.field = field;
    }

    public static TickType valueOf(int field) {
        for (TickType t : values()) {
            if (field == t.field) {
                return t;
            }
        }
        return null;
    }
}
