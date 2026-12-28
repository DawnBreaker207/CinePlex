package com.dawn.booking.service;

import com.dawn.booking.dto.request.CounterSaleRequest;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.common.core.model.AuthenticatedUser;

/** Box-office sale: staff takes payment at the desk, the booking is confirmed immediately. */
public interface CounterSaleService {

    ReservationResponse sell(CounterSaleRequest request, AuthenticatedUser staff);
}
