package cz.kso.fabric.numismatics.services.imports;

import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.api.model.BackupImageDTO;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.CollectionBackupDTO;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.utils.MapperUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Component
public class ImportValidator {

    @Value("${NUMISMATICS_MAX_IMAGE_BYTES:10485760}")
    private long maxImageBytes;

    @Value("${NUMISMATICS_MAX_BACKUP_BYTES:268435456}")
    private long maxBackupBytes;

    public ValidatedBackup validate(CollectionBackupDTO backup) {
        require(backup != null, "Missing backup");
        require(CollectionBackupDTO.FormatEnum.FABRIC_NUMISMATICS.equals(backup.getFormat()),
                "Unsupported backup format");
        require(CollectionBackupDTO.VersionEnum.NUMBER_1.equals(backup.getVersion()),
                "Unsupported backup version");
        require(backup.getExportedAt() != null, "Missing exportedAt");

        var periods = index(backup.getPeriods(), PeriodDTO::getId, "period");
        var rulers = index(backup.getRulers(), RulerDTO::getId, "ruler");
        var coins = index(backup.getCoins(), CoinDTO::getId, "coin");
        var images = index(backup.getImages(), BackupImageDTO::getFileId, "image");

        var periodNames = new HashSet<String>();
        var rulerNames = new HashSet<String>();
        var referencedImages = new HashSet<UUID>();
        var mediaOwners = new HashSet<UUID>();

        for (var period : periods.values()) {
            validatePeriod(period);
            require(periodNames.add(normalizeName(period.getName())),
                    "Duplicate period name: %s", period.getName());
        }

        for (var ruler : rulers.values()) {
            validateRuler(ruler);

            require(rulerNames.add(normalizeName(ruler.getName())),
                    "Duplicate ruler name: %s", ruler.getName());

            validateReferences(ruler.getPeriodIds(), periods.keySet(),
                               false, "ruler periods", ruler.getId());

            if (MapperUtils.unwrap(ruler.getPortraitFileId()) != null) {
                require(mediaOwners.add(ruler.getId()),
                        "Duplicate Storage directory owner: %s", ruler.getId());
                validateImageReference(MapperUtils.unwrap(ruler.getPortraitFileId()),
                                       images, referencedImages);
            }
        }

        for (var period : periods.values()) {
            var defaultRulerId = MapperUtils.unwrap(period.getDefaultRuler());
            if (defaultRulerId == null) {
                continue;
            }

            var ruler = rulers.get(defaultRulerId);

            require(ruler != null, "Default ruler not found: %s", defaultRulerId);

            require(ruler.getPeriodIds().contains(period.getId()),
                    "Default ruler %s is not a member of period %s",
                    ruler.getId(), period.getId());
        }

        long coinCount = 0;

        for (var coin : coins.values()) {
            validateCoin(coin);

            validateReferences(coin.getPeriodIds(), periods.keySet(),
                               true, "coin periods", coin.getId());

            validateReferences(coin.getRulerIds(), rulers.keySet(),
                               true, "coin rulers", coin.getId());

            if (MapperUtils.unwrap(coin.getPhotoFileId()) != null
                    || MapperUtils.unwrap(coin.getMintMarkFileId()) != null) {
                require(mediaOwners.add(coin.getId()),
                        "Duplicate Storage directory owner: %s", coin.getId());
            }

            validateImageReference(MapperUtils.unwrap(coin.getPhotoFileId()),
                                   images, referencedImages);

            validateImageReference(MapperUtils.unwrap(coin.getMintMarkFileId()),
                                   images, referencedImages);

            if (MapperUtils.unwrap(coin.getPhotoFileId()) != null
                    && MapperUtils.unwrap(coin.getMintMarkFileId()) != null) {
                var photo = images.get(MapperUtils.unwrap(coin.getPhotoFileId()));
                var mintMark = images.get(MapperUtils.unwrap(coin.getMintMarkFileId()));

                require(!sameFileName(photo, mintMark),
                        "Different images of coin %s use the same filename",
                        coin.getId());
            }

            try {
                coinCount = Math.addExact(coinCount, coin.getQuantity());
            } catch (ArithmeticException e) {
                throw new BadRequestException("Total coin count exceeds int64");
            }
        }

        require(referencedImages.equals(images.keySet()),
                "Backup contains unreferenced images");

        long encodedBytes = 0;

        for (var image : images.values()) {
            validateImageMetadata(image);

            try {
                encodedBytes = Math.addExact(encodedBytes,
                                             image.getContentBase64().length());
            } catch (ArithmeticException e) {
                throw new BadRequestException("Backup exceeds configured size limit");
            }

            require(encodedBytes <= maxBackupBytes,
                    "Encoded images exceed configured backup size limit");

            decodeImage(image);
        }

        return new ValidatedBackup(
                List.copyOf(periods.values()),
                List.copyOf(rulers.values()),
                List.copyOf(coins.values()),
                Map.copyOf(images),
                coinCount
        );
    }

    public byte[] decodeImage(BackupImageDTO image) {
        var encoded = image.getContentBase64();

        require(encoded != null && !encoded.isEmpty(),
                "Missing image content: %s", image.getFileId());

        require(maxImageBytes > 0 && maxImageBytes <= Integer.MAX_VALUE,
                "Invalid configured image size limit");

        long maxEncodedBytes = 4L * ((maxImageBytes + 2L) / 3L);

        require(encoded.length() <= maxEncodedBytes,
                "Image exceeds configured size limit: %s", image.getFileId());

        byte[] content;

        try {
            content = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid Base64 image: %s",
                                          image.getFileId());
        }

        require(content.length > 0 && content.length <= maxImageBytes,
                "Invalid image size: %s", image.getFileId());

        var contentType = image.getContentType().toString();

        boolean matches = switch (contentType) {
            case "image/jpeg" -> startsWith(content, 0, 0xff, 0xd8, 0xff);
            case "image/png" -> startsWith(content, 0,
                                         0x89, 0x50, 0x4e, 0x47,
                                         0x0d, 0x0a, 0x1a, 0x0a);
            case "image/webp" -> startsWith(content, 0, 'R', 'I', 'F', 'F')
                    && startsWith(content, 8, 'W', 'E', 'B', 'P');
            default -> false;
        };

        require(matches, "Image signature does not match content type: %s",
                image.getFileId());

        return content;
    }

    private static void validatePeriod(PeriodDTO period) {
        text(period.getName(), 250, true, "period name");
        text(MapperUtils.unwrap(period.getShortName()), 250, false, "shortName");
        text(MapperUtils.unwrap(period.getDefaultMint()), 250, false, "defaultMint");
        if (MapperUtils.unwrap(period.getDefaultMetal()) != null) {
            text(MapperUtils.unwrap(period.getDefaultMetal()), 80, true, "defaultMetal");
        }
        text(MapperUtils.unwrap(period.getDefaultNominal()), 250, false, "defaultNominal");

        require(period.getOrder() != null && period.getOrder() >= 0,
                "Invalid period order: %s", period.getId());

        timestamps(period.getCreatedAt(), period.getUpdatedAt(), period.getId());
    }

    private static void validateRuler(RulerDTO ruler) {
        text(ruler.getName(), 250, true, "ruler name");
        text(MapperUtils.unwrap(ruler.getLifeSpan()), 1000, false, "lifeSpan");
        text(MapperUtils.unwrap(ruler.getReign()), 1000, false, "reign");
        text(MapperUtils.unwrap(ruler.getMonetaryReform()), 1000, false, "monetaryReform");

        timestamps(ruler.getCreatedAt(), ruler.getUpdatedAt(), ruler.getId());
    }

    private static void validateCoin(CoinDTO coin) {
        text(coin.getDenomination(), 250, true, "denomination");
        text(MapperUtils.unwrap(coin.getFraction()), 250, false, "fraction");
        text(MapperUtils.unwrap(coin.getMintYear()), 250, false, "mintYear");
        text(MapperUtils.unwrap(coin.getMint()), 250, false, "mint");
        text(MapperUtils.unwrap(coin.getMintMaster()), 250, false, "mintMaster");
        text(MapperUtils.unwrap(coin.getMintMark()), 250, false, "mintMark");
        text(MapperUtils.unwrap(coin.getCatalogReference()), 4000, false, "catalogReference");
        text(MapperUtils.unwrap(coin.getCondition()), 250, false, "condition");
        text(MapperUtils.unwrap(coin.getDefectDescription()), 10000, false, "defectDescription");
        text(coin.getMetal(), 80, true, "metal");
        text(MapperUtils.unwrap(coin.getPrescribedFineness()), 250, false, "prescribedFineness");
        text(MapperUtils.unwrap(coin.getPurchaseSource()), 1000, false, "purchaseSource");
        text(MapperUtils.unwrap(coin.getNotes()), 20000, false, "notes");

        nonNegative(MapperUtils.unwrap(coin.getWeight()), "weight");
        nonNegative(MapperUtils.unwrap(coin.getAverageWeight()), "averageWeight");
        nonNegative(MapperUtils.unwrap(coin.getDiameter()), "diameter");
        nonNegative(MapperUtils.unwrap(coin.getAverageDiameter()), "averageDiameter");
        nonNegative(MapperUtils.unwrap(coin.getPurchasePrice()), "purchasePrice");

        require(coin.getQuantity() != null && coin.getQuantity() >= 0,
                "Invalid coin quantity: %s", coin.getId());

        timestamps(coin.getCreatedAt(), coin.getUpdatedAt(), coin.getId());
    }

    private static void validateImageMetadata(BackupImageDTO image) {
        var name = image.getFileName();

        text(name, 255, true, "fileName");

        require(!name.equals(".") && !name.equals("..")
                        && !name.contains("/") && !name.contains("\\")
                        && name.codePoints().noneMatch(Character::isISOControl),
                "Unsafe image filename: %s", image.getFileId());

        require(image.getContentType() != null,
                "Missing image content type: %s", image.getFileId());

        require(image.getContentBase64() != null,
                "Missing image content: %s", image.getFileId());
    }

    private static void validateImageReference(
            UUID fileId,
            Map<UUID, BackupImageDTO> images,
            Set<UUID> referencedImages) {

        if (fileId == null) {
            return;
        }

        require(images.containsKey(fileId),
                "Referenced image not found: %s", fileId);

        require(referencedImages.add(fileId),
                "Image is referenced by multiple media slots: %s", fileId);
    }

    private static void validateReferences(
            Collection<UUID> references,
            Set<UUID> validIds,
            boolean nonEmpty,
            String label,
            UUID ownerId) {

        require(references != null, "Missing %s for %s", label, ownerId);
        require(!nonEmpty || !references.isEmpty(),
                "Empty %s for %s", label, ownerId);

        var distinct = new HashSet<UUID>();

        for (var reference : references) {
            require(reference != null && validIds.contains(reference),
                    "Invalid %s reference on %s: %s", label, ownerId, reference);

            require(distinct.add(reference),
                    "Duplicate %s reference on %s: %s", label, ownerId, reference);
        }
    }

    private static <T> Map<UUID, T> index(
            Collection<T> items,
            Function<T, UUID> idGetter,
            String label) {

        require(items != null, "Missing %s collection", label);

        var indexed = new LinkedHashMap<UUID, T>();

        for (var item : items) {
            require(item != null, "Null %s entry", label);

            var id = idGetter.apply(item);

            require(id != null, "Missing %s ID", label);
            require(indexed.putIfAbsent(id, item) == null,
                    "Duplicate %s ID: %s", label, id);
        }

        return indexed;
    }

    private static void text(String value, int maxLength,
                             boolean required, String label) {
        require(!required || (value != null && !value.isBlank()),
                "Missing %s", label);

        if (value == null) {
            return;
        }

        require(value.codePointCount(0, value.length()) <= maxLength,
                "%s is too long", label);

        require(value.indexOf('\0') < 0, "%s contains a NUL character", label);

        require(!required || value.equals(value.strip()),
                "%s is not normalized", label);
    }

    private static void nonNegative(BigDecimal value, String label) {
        require(value == null || value.signum() >= 0,
                "%s must not be negative", label);
    }

    private static void timestamps(
            OffsetDateTime createdAt, OffsetDateTime updatedAt, UUID id) {
        require(createdAt != null && updatedAt != null,
                "Missing timestamps: %s", id);
    }

    private static boolean startsWith(byte[] data, int offset, int... signature) {
        if (data.length < offset + signature.length) {
            return false;
        }

        for (int i = 0; i < signature.length; i++) {
            if (Byte.toUnsignedInt(data[offset + i]) != signature[i]) {
                return false;
            }
        }

        return true;
    }

    private static String normalizeName(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean sameFileName(BackupImageDTO a, BackupImageDTO b) {
        return java.util.Objects.equals(a.getFileName(), b.getFileName());
    }

    private static void require(boolean valid, String message, Object... args) {
        if (!valid) {
            throw new BadRequestException(message, args);
        }
    }
}
