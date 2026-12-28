package com.dawn.common.core.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FileSignatureValidator")
class FileSignatureValidatorTest {

    @Test
    void validPngHeader_isSafe() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        assertThat(FileSignatureValidator.isSafe(png)).isTrue();
    }

    @Test
    void windowsPeExecutable_isRejected() {
        assertThat(FileSignatureValidator.isSafe(new byte[]{0x4D, 0x5A, 0x00, 0x01})).isFalse();
    }

    @Test
    void linuxElf_isRejected() {
        assertThat(FileSignatureValidator.isSafe(new byte[]{0x7F, 'E', 'L', 'F'})).isFalse();
    }

    @Test
    void disguisedPhpWebShell_isRejected() {
        byte[] payload = "GIF89a<?php system($_GET['c']); ?>".getBytes(StandardCharsets.UTF_8);
        assertThat(FileSignatureValidator.isSafe(payload)).isFalse();
    }

    @Test
    void emptyBytes_isRejected() {
        assertThat(FileSignatureValidator.isSafe(new byte[0])).isFalse();
        assertThat(FileSignatureValidator.isSafe(null)).isFalse();
    }
}
