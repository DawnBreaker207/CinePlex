package com.dawn.booking.service;

import com.dawn.booking.dto.request.CounterComboOrderRequest;
import com.dawn.booking.dto.response.ComboOrderResponse;
import com.dawn.common.core.model.AuthenticatedUser;

import java.util.List;

public interface ComboOrderService {
    ComboOrderResponse counterSell(CounterComboOrderRequest request, AuthenticatedUser staff);

    List<ComboOrderResponse> listPendingPickups(String query);

    ComboOrderResponse collect(String orderCode, AuthenticatedUser staff);
}
