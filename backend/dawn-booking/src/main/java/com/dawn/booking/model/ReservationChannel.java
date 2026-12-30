package com.dawn.booking.model;

public enum ReservationChannel {
    /** Booked and paid by the customer on the website. */
    ONLINE,
    /** Sold by staff at the box office; user_id is the staff member, the customer is in customer_*. */
    COUNTER
}
