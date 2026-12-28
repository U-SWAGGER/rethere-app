package com.rethere.photo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * 받은 사진을 새 JPEG로 다시 그린다. 보이는 것만 옮기므로 촬영 위치, 기기 이름 같은 숨은 정보가 모두 빠진다.
 * 원본에 위치가 들어 있을 수 있어서 메모리에서만 다룬다. ImageIO가 임시 파일을 만들지 않게 스트림도 직접 고른다.
 *
 * <p>돌려서 찍은 표시도 함께 빠진다. 화면이 보내기 전에 바로 세워서 그린다 (frontend/src/photos.ts).
 */
public final class PhotoCleaner {

    /** 작은 파일도 풀면 아주 커질 수 있다. 풀기 전에 가로 세로를 보고 막는다. */
    static final int MAX_PIXELS = 16_000_000;

    private static final Set<String> FORMATS = Set.of("jpeg", "png");
    private static final float QUALITY = 0.85f;

    private PhotoCleaner() {
    }

    /** @throws IllegalArgumentException JPEG나 PNG가 아니거나, 깨졌거나, 너무 크면 */
    public static byte[] toJpeg(byte[] input) {
        try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("사진이 아니다");
            }
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase())) {
                    throw new IllegalArgumentException("JPEG나 PNG가 아니다");
                }
                reader.setInput(in, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new IllegalArgumentException("사진이 너무 크다");
                }
                return write(reader.read(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            // 깨진 파일은 IOException이 아닌 오류도 낸다
            throw new IllegalArgumentException("사진을 읽을 수 없다", e);
        }
    }

    private static byte[] write(BufferedImage photo) throws IOException {
        // JPEG에는 투명한 곳이 없다. 흰 바탕에 그린다
        var plain = new BufferedImage(photo.getWidth(), photo.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = plain.createGraphics();
        g.drawImage(photo, 0, 0, Color.WHITE, null);
        g.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(plain, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
