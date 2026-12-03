package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.User;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ProfileAvatar {
    private ProfileAvatar() {}

    public static void validate(String avatar) {
        if (avatar == null) {
            return;
        }
        if (avatar.length() > User.MAX_AVATAR_DATA_URI_LENGTH) {
            throw tooLarge();
        }
        int comma = avatar.indexOf(',');
        String header = comma < 0 ? "" : avatar.substring(0, comma + 1).toLowerCase(Locale.ROOT);
        String format = switch (header) {
            case "data:image/jpeg;base64,", "data:image/jpg;base64," -> "JPEG";
            case "data:image/png;base64," -> "PNG";
            case "data:image/webp;base64," -> "WebP";
            default -> throw invalidFormat();
        };
        byte[] image;
        try {
            image = Base64.getDecoder().decode(avatar.substring(comma + 1));
        } catch (IllegalArgumentException ex) {
            throw invalidFormat();
        }
        if (image.length > User.MAX_AVATAR_BYTES) {
            throw tooLarge();
        }
        if (!(format.equals("WebP") ? isWebP(image) : hasImageHeader(image, format))) {
            throw invalidFormat();
        }
    }

    private static boolean hasImageHeader(byte[] image, String format) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(image))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            var reader = readers.next();
            try {
                if (!format.equalsIgnoreCase(reader.getFormatName())) {
                    return false;
                }
                // Identify the image without decompressing the pixels.
                reader.setInput(input, true, true);
                return reader.getWidth(0) > 0 && reader.getHeight(0) > 0;
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            return false;
        }
    }

    private static boolean isWebP(byte[] image) {
        ByteBuffer data = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN);
        return image.length >= 20 && webPChunkType(data, 0).equals("RIFF")
                && data.getInt(4) == image.length - 8 && webPChunkType(data, 8).equals("WEBP")
                && containsWebPImage(data, 12, image.length, true);
    }

    private static boolean containsWebPImage(ByteBuffer data, int offset, int end, boolean allowAnimation) {
        boolean foundImage = false;
        while (end - offset >= 8) {
            int length = data.getInt(offset + 4);
            int payload = offset + 8;
            if (length < 0 || length > end - payload || (length % 2 == 1 && length == end - payload)) {
                return false;
            }
            foundImage |= switch (webPChunkType(data, offset)) {
                // The VP8 key-frame start code and VP8L lossless signature follow the chunk header.
                case "VP8 " -> length > 10 && (data.get(payload) & 1) == 0
                        && data.get(payload + 3) == (byte) 0x9d
                        && data.get(payload + 4) == 0x01 && data.get(payload + 5) == 0x2a;
                case "VP8L" -> length > 5 && data.get(payload) == 0x2f && (data.get(payload + 4) & 0xe0) == 0;
                case "ANMF" -> allowAnimation && length > 16
                        && containsWebPImage(data, payload + 16, payload + length, false);
                default -> false;
            };
            offset = payload + length + length % 2;
        }
        return foundImage && offset == end;
    }

    private static String webPChunkType(ByteBuffer data, int offset) {
        return new String(data.array(), offset, 4, StandardCharsets.US_ASCII);
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Avatar must be at most 2 MB");
    }

    private static ResponseStatusException invalidFormat() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Avatar must be a base64-encoded JPG, PNG or WebP image");
    }
}
