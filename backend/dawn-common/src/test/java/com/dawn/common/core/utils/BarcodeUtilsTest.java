package com.dawn.common.core.utils;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class BarcodeUtilsTest {

    @Test
    void generatesValidBase64PngCode128Barcode() {
        String encoded = BarcodeUtils.generateCode128("CPX-123456", 240, 80);
        assertThat(encoded).isNotBlank();
        byte[] png = Base64.getDecoder().decode(encoded);
        // PNG magic signature: 0x89 0x50 0x4E 0x47
        assertThat(png.length).isGreaterThan(100);
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 0x50);
    }
}
