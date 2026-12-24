package cz.kso.fabric.numismatics.fixtures;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

public final class ImageFixture {

    private ImageFixture() {
    }

    // One-pixel PNG. No external files or running Storage instance needed.
    public static final String BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4////fwAJ+wP9KobjigAAAABJRU5ErkJggg==";

    public static byte[] bytes() {
        return Base64.getDecoder().decode(BASE64);
    }

    public static String sha256() throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes()));
    }
}
