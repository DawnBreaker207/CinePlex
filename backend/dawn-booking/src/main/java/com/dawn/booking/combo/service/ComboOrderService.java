package com.dawn.booking.combo.service;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.common.core.model.AuthenticatedUser;

import java.util.List;

public interface ComboOrderService {
    ComboOrderResponse counterSell(CounterComboOrderRequest request, AuthenticatedUser staff);

    List<ComboOrderResponse> listPendingPickups(String query);

    ComboOrderResponse collect(String orderCode, AuthenticatedUser staff);
}
