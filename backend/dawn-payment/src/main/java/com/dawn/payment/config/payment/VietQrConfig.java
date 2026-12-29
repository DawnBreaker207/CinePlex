package com.dawn.payment.config.payment;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "payment.vietqr")
@Getter
@Setter
public class VietQrConfig {

    private String bankBin = "970422";
    private String accountNo = "";
    private String accountName = "CINEPLEX CINEMA";
    private String webhookSecret = "";
    private String checkoutBaseUrl = "";
}
