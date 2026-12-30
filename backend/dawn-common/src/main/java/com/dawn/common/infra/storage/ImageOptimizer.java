package com.dawn.common.infra.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.Semaphore;

/**
 * CPU-bounded image optimizer that resizes oversized uploads and re-encodes them as compact JPEG
 * (or WebP when an ImageIO WebP writer is present) while stripping metadata.
 */
@Component
@Slf4j
public class ImageOptimizer {

    private static final int DEFAULT_MAX_DIMENSION = 1600;
    private static final float DEFAULT_QUALITY = 0.82f;
    private final Semaphore cpuPermits = new Semaphore(Math.max(2, Runtime.getRuntime().availableProcessors() / 2));

    public OptimizedImage optimize(byte[] input, int maxDimension) {
        if (input == null || input.length == 0) {
            throw new IllegalArgumentException("Image bytes must not be empty");
        }
        int targetMax = maxDimension > 0 ? maxDimension : DEFAULT_MAX_DIMENSION;
        try {
            cpuPermits.acquire();
            try {
                BufferedImage original = ImageIO.read(new ByteArrayInputStream(input));
                if (original == null) {
                    throw new IllegalArgumentException("Unsupported or corrupted image payload");
                }
                BufferedImage resized = scaleDownIfNeeded(original, targetMax);
                return encodeCompact(resized);
            } finally {
                cpuPermits.release();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to decode image payload", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while optimizing image", e);
        }
    }

    private BufferedImage scaleDownIfNeeded(BufferedImage src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        int targetW = w;
        int targetH = h;
        if (w > maxDim || h > maxDim) {
            double scale = Math.min((double) maxDim / w, (double) maxDim / h);
            targetW = Math.max(1, (int) Math.round(w * scale));
            targetH = Math.max(1, (int) Math.round(h * scale));
        }
        BufferedImage rgb = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, targetW, targetH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, targetW, targetH, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private OptimizedImage encodeCompact(BufferedImage image) {
        String format = hasWriter("webp") ? "webp" : "jpeg";
        String contentType = "webp".equals(format) ? "image/webp" : "image/jpeg";
        String ext = "webp".equals(format) ? "webp" : "jpg";
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(format);
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(DEFAULT_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), param);
            ios.flush();
            return new OptimizedImage(baos.toByteArray(), contentType, ext);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode optimized image", e);
        } finally {
            writer.dispose();
        }
    }

    private boolean hasWriter(String formatName) {
        return ImageIO.getImageWritersByFormatName(formatName).hasNext();
    }

    public record OptimizedImage(byte[] bytes, String contentType, String extension) {
    }
}
