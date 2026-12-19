package com.securepay.backend.dto;

import lombok.Data;

@Data
public class PaymentVerificationRequest {
    private boolean approve = true;
    private String verificationCode;
    private String note;
}
