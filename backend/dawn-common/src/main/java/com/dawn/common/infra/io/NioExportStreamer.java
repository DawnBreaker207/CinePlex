package com.dawn.common.infra.io;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Zero-copy NIO streaming helper avoiding full-file JVM heap buffering for large report downloads.
 */
@Component
public class NioExportStreamer {

    private static final int DIRECT_BUFFER_SIZE = 64 * 1024;

    public StreamingResponseBody streamFileZeroCopy(Path filePath) {
        return outputStream -> {
            try (FileChannel source = FileChannel.open(filePath, StandardOpenOption.READ);
                 WritableByteChannel target = Channels.newChannel(outputStream)) {
                long position = 0;
                long size = source.size();
                while (position < size) {
                    long transferred = source.transferTo(position, size - position, target);
                    if (transferred <= 0) {
                        break;
                    }
                    position += transferred;
                }
            }
        };
    }

    public long streamDirectBuffer(Path sourcePath, OutputStream outputStream) throws IOException {
        ByteBuffer direct = ByteBuffer.allocateDirect(DIRECT_BUFFER_SIZE);
        long total = 0;
        try (FileChannel source = FileChannel.open(sourcePath, StandardOpenOption.READ);
             WritableByteChannel target = Channels.newChannel(outputStream)) {
            while (source.read(direct) != -1) {
                direct.flip();
                while (direct.hasRemaining()) {
                    total += target.write(direct);
                }
                direct.clear();
            }
        }
        return total;
    }

    public long writeWithIntegrityTrailer(Path outputPath, String header, byte[] body, String sha256Hex)
            throws IOException {
        ByteBuffer headerBuf = ByteBuffer.wrap(header.getBytes(StandardCharsets.UTF_8));
        ByteBuffer bodyBuf = ByteBuffer.wrap(body);
        ByteBuffer trailerBuf = ByteBuffer.wrap(
                ("\n--- INTEGRITY-SHA256: " + sha256Hex + " ---\n").getBytes(StandardCharsets.UTF_8));
        ByteBuffer[] buffers = {headerBuf, bodyBuf, trailerBuf};
        try (FileChannel channel = FileChannel.open(
                outputPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            long expected = (long) headerBuf.remaining() + bodyBuf.remaining() + trailerBuf.remaining();
            long written = 0;
            while (written < expected) {
                long step = channel.write(buffers);
                if (step <= 0) {
                    break;
                }
                written += step;
            }
            return written;
        }
    }
}
