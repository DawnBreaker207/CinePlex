package com.dawn.common.infra.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class NioExportStreamerTest {

    private final NioExportStreamer streamer = new NioExportStreamer();

    @Test
    void streamsFileZeroCopyAndWithDirectBuffer(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("report.txt");
        byte[] content = "CinePlex Report Row 1\nRow 2\n".getBytes(StandardCharsets.UTF_8);
        Files.write(file, content);

        ByteArrayOutputStream outZero = new ByteArrayOutputStream();
        streamer.streamFileZeroCopy(file).writeTo(outZero);
        assertThat(outZero.toByteArray()).isEqualTo(content);

        ByteArrayOutputStream outDirect = new ByteArrayOutputStream();
        long count = streamer.streamDirectBuffer(file, outDirect);
        assertThat(count).isEqualTo(content.length);
        assertThat(outDirect.toByteArray()).isEqualTo(content);
    }

    @Test
    void writesFileWithIntegrityTrailer(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("signed.csv");
        long written = streamer.writeWithIntegrityTrailer(out, "HDR\n", "a,b\n".getBytes(StandardCharsets.UTF_8), "deadbeef");
        String text = Files.readString(out, StandardCharsets.UTF_8);
        assertThat(written).isEqualTo(text.getBytes(StandardCharsets.UTF_8).length);
        assertThat(text).startsWith("HDR\na,b\n").contains("INTEGRITY-SHA256: deadbeef");
    }
}
