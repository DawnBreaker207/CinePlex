package com.dawn.common.core.security;

import java.nio.charset.StandardCharsets;

/** Accepts supported raster-image signatures and rejects executable or script payloads. */
public final class FileSignatureValidator {

    private FileSignatureValidator() {
    }

    public static boolean isSafe(byte[] headerBytes) {
        if (headerBytes == null || headerBytes.length == 0) {
            return false;
        }
        return hasSupportedImageSignature(headerBytes)
                && !hasExecutableSignature(headerBytes)
                && !hasScriptPayload(headerBytes);
    }

    private static boolean hasSupportedImageSignature(byte[] data) {
        boolean png = data.length >= 8
                && data[0] == (byte) 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G'
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A;
        boolean jpeg = data.length >= 3
                && data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 && data[2] == (byte) 0xFF;
        boolean gif = data.length >= 6
                && data[0] == 'G' && data[1] == 'I' && data[2] == 'F'
                && data[3] == '8' && (data[4] == '7' || data[4] == '9') && data[5] == 'a';
        boolean webp = data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
        return png || jpeg || gif || webp;
    }

    private static boolean hasExecutableSignature(byte[] data) {
        if (data.length >= 2 && data[0] == 0x4D && data[1] == 0x5A) { // PE/MZ
            return true;
        }
        if (data.length >= 4 && data[0] == 0x7F && data[1] == 'E' && data[2] == 'L' && data[3] == 'F') { // ELF
            return true;
        }
        if (data.length >= 4 && data[0] == (byte) 0xCA && data[1] == (byte) 0xFE
                && data[2] == (byte) 0xBA && data[3] == (byte) 0xBE) { // Java class / Mach-O
            return true;
        }
        return data.length >= 2 && data[0] == '#' && data[1] == '!';
    }

    private static boolean hasScriptPayload(byte[] data) {
        int len = Math.min(data.length, 512);
        String prefix = new String(data, 0, len, StandardCharsets.US_ASCII).toLowerCase();
        return prefix.contains("<script")
                || prefix.contains("<?php")
                || prefix.contains("<%");
    }
}
