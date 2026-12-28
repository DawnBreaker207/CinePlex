package com.dawn.booking.service;

import com.dawn.booking.dto.response.VoucherDiscountDTO;



public interface VoucherApplicationService {

    VoucherDiscountDTO applyVoucher(String reservationId, String code);
}
