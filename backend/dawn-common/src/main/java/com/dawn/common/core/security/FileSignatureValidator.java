package com.dawn.common.core.security;

import java.nio.charset.StandardCharsets;

/**
 * Defensive file inspection: blocks executables, shell scripts, and disguised script payloads
 * uploaded under image MIME types.
 */
public final class FileSignatureValidator {

    private FileSignatureValidator() {
    }

    public static boolean isSafe(byte[] headerBytes) {
        if (headerBytes == null || headerBytes.length == 0) {
            return false;
        }
        return !hasExecutableSignature(headerBytes) && !hasScriptPayload(headerBytes);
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
