package cz.kso.fabric.numismatics.services.imports;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.ManifestDTO;
import cz.kso.fabric.numismatics.api.model.ManifestFileDTO;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.exceptions.BackupTooLargeException;
import cz.kso.fabric.numismatics.utils.MapperUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;

@Component
@RequiredArgsConstructor
public class ImportValidator {

    private static final Set<String> JSON_FILES = Set.of(
            "manifest.json", "periods.json", "rulers.json", "coins.json");

    private final ObjectMapper objectMapper;

    @Value("${NUMISMATICS_MAX_EXPANDED_BACKUP_BYTES:1073741824}")
    private long maxExpandedBytes;

    @Value("${NUMISMATICS_MAX_FILE_BYTES:268435456}")
    private long maxFileBytes;

    @Value("${NUMISMATICS_MAX_JSON_BYTES:33554432}")
    private long maxJsonBytes;

    @Value("${NUMISMATICS_MAX_BACKUP_ENTRIES:100000}")
    private int maxEntries;

    public ValidatedBackup validate(ZipFile zip) throws IOException {
        var entries = new HashMap<String, ZipArchiveEntry>();
        var media = new HashMap<UUID, ZipArchiveEntry>();
        var pathsById = new HashMap<UUID, String>();
        var hashes = new HashMap<UUID, String>();
        long totalBytes = 0;

        // Verify every entry, including files that will not be restored.
        var enumeration = zip.getEntries();
        while (enumeration.hasMoreElements()) {
            var entry = enumeration.nextElement();
            var name = entry.getName();

            require(entries.putIfAbsent(name, entry) == null,
                    "Duplicate ZIP entry: %s", name);
            checkLimit(entries.size(), maxEntries, "ZIP entry count");
            require(Arrays.equals(entry.getRawName(), name.getBytes(StandardCharsets.UTF_8)),
                    "Invalid ZIP entry name: %s", name);
            require(!entry.isUnixSymlink() && zip.canReadEntryData(entry),
                    "Unsupported ZIP entry: %s", name);
            int kind = entry.getUnixMode() & 0170000;
            require(kind == 0 || kind == (entry.isDirectory() ? 0040000 : 0100000),
                    "Unsupported ZIP entry type: %s", name);
            require(entry.getMethod() == ZipEntry.STORED || entry.getMethod() == ZipEntry.DEFLATED,
                    "Unsupported ZIP compression method: %s", name);

            boolean json = JSON_FILES.contains(name) && !entry.isDirectory();
            UUID fileId = null;
            if (!json) {
                require(name.startsWith("media/"), "Unexpected ZIP entry: %s", name);
                if (!name.equals("media/")) {
                    var path = entry.isDirectory() ? name.substring(0, name.length() - 1) : name;
                    var parts = path.substring("media/".length()).split("/", -1);
                    require(parts.length <= 64, "ZIP path is too deeply nested: %s", name);
                    var prefix = new StringBuilder("media/");
                    for (int i = 0; i < parts.length; i++) {
                        var id = canonicalUuid(parts[i]);
                        boolean directory = i < parts.length - 1 || entry.isDirectory();
                        prefix.append(parts[i]).append(directory ? "/" : "");
                        var previous = pathsById.putIfAbsent(id, prefix.toString());
                        require(previous == null || previous.equals(prefix.toString()),
                                "Storage UUID appears at multiple ZIP paths: %s", id);
                        if (!directory) {
                            fileId = id;
                        }
                    }
                    if (fileId != null) {
                        require(media.putIfAbsent(fileId, entry) == null,
                                "Duplicate Storage file ID: %s", fileId);
                    }
                }
            }

            var digest = sha256();
            var crc = new CRC32();
            long size = 0;
            long entryLimit = json ? maxJsonBytes : maxFileBytes;
            checkLimit(entry.getSize(), entryLimit, name);
            try (var input = zip.getInputStream(entry)) {
                var buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    size += read;
                    totalBytes += read;
                    checkLimit(size, entryLimit, name);
                    checkLimit(totalBytes, maxExpandedBytes, "Expanded backup");
                    crc.update(buffer, 0, read);
                    if (fileId != null) {
                        digest.update(buffer, 0, read);
                    }
                }
            }
            require(size == entry.getSize() && crc.getValue() == entry.getCrc(),
                    "Invalid ZIP content: %s", name);
            require(!entry.isDirectory() || size == 0,
                    "ZIP directory contains data: %s", name);
            if (fileId != null) {
                hashes.put(fileId, HexFormat.of().formatHex(digest.digest()));
            }
        }

        require(entries.keySet().containsAll(JSON_FILES), "Missing backup JSON files");

        var manifestNode = readJson(zip, entries.get("manifest.json"));
        require(manifestNode.isObject(), "Invalid manifest");
        requireFields(manifestNode, "format", "version", "exportedAt", "serviceVersion", "files");
        require(manifestNode.path("format").isTextual()
                        && "fabric-numismatics".equals(manifestNode.path("format").textValue())
                        && manifestNode.path("version").isIntegralNumber()
                        && manifestNode.path("version").canConvertToInt()
                        && manifestNode.path("version").intValue() == 3,
                "Unsupported backup format or version");
        require(manifestNode.path("serviceVersion").isTextual()
                        && !manifestNode.path("serviceVersion").textValue().isBlank()
                        && manifestNode.path("exportedAt").isTextual()
                        && manifestNode.path("files").isArray(),
                "Invalid manifest metadata");
        for (var item : manifestNode.path("files")) {
            require(item.isObject(), "Invalid manifest file");
            requireFields(item, "fileId", "contentType", "contentHash");
            for (var field : List.of("fileId", "contentType", "contentHash")) {
                require(item.path(field).isTextual(), "Invalid manifest file field: %s", field);
            }
            canonicalUuid(item.path("fileId").textValue());
        }

        var manifest = objectMapper.treeToValue(manifestNode, ManifestDTO.class);
        require(manifest.getExportedAt() != null, "Missing exportedAt");

        var files = new HashMap<UUID, ValidatedBackup.BackupFile>();
        for (ManifestFileDTO file : manifest.getFiles()) {
            var id = file.getFileId();
            require(file.getContentType() != null && !file.getContentType().isBlank()
                            && file.getContentType().codePoints().noneMatch(Character::isISOControl),
                    "Invalid content type: %s", id);
            require(file.getContentHash() != null && file.getContentHash().matches("[a-f0-9]{64}"),
                    "Invalid content hash: %s", id);
            var entry = media.get(id);
            require(entry != null, "Manifest file not found in ZIP: %s", id);
            require(file.getContentHash().equals(hashes.get(id)),
                    "Content hash mismatch: %s", id);
            require(files.putIfAbsent(id, new ValidatedBackup.BackupFile(file, entry)) == null,
                    "Duplicate manifest file ID: %s", id);
        }

        var periods = index(readList(zip, entries.get("periods.json"), PeriodDTO.class,
                "id", "name", "shortName", "defaultMint", "defaultMetal", "defaultRuler",
                "defaultNominal", "order", "createdAt", "updatedAt"), PeriodDTO::getId, "period");
        var rulers = index(readList(zip, entries.get("rulers.json"), RulerDTO.class,
                "id", "periodIds", "name", "lifeSpan", "reign", "monetaryReform",
                "portraitFileId", "createdAt", "updatedAt"), RulerDTO::getId, "ruler");
        var coins = index(readList(zip, entries.get("coins.json"), CoinDTO.class,
                "id", "periodIds", "rulerIds", "denomination", "fraction", "mintYear",
                "mint", "mintMaster", "mintMark", "catalogReference", "condition",
                "defectDescription", "metal", "prescribedFineness", "weight", "averageWeight",
                "diameter", "averageDiameter", "purchasePrice", "purchaseSource", "quantity",
                "notes", "photoFileId", "mintMarkFileId", "createdAt", "updatedAt"),
                CoinDTO::getId, "coin");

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
                                       files, referencedImages);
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
                                   files, referencedImages);

            validateImageReference(MapperUtils.unwrap(coin.getMintMarkFileId()),
                                   files, referencedImages);

            try {
                coinCount = Math.addExact(coinCount, coin.getQuantity());
            } catch (ArithmeticException e) {
                throw new BadRequestException("Total coin count exceeds int64");
            }
        }

        var warnings = new ArrayList<String>();
        long ignored = media.size() - referencedImages.size();
        if (ignored > 0) {
            warnings.add("Skipping %d unreferenced Storage files".formatted(ignored));
        }
        files.keySet().retainAll(referencedImages);

        return new ValidatedBackup(List.copyOf(periods.values()),
                                   List.copyOf(rulers.values()),
                                   List.copyOf(coins.values()),
                                   Map.copyOf(files), coinCount, List.copyOf(warnings));
    }

    private JsonNode readJson(ZipFile zip, ZipArchiveEntry entry) throws IOException {
        try (var input = zip.getInputStream(entry)) {
            var node = objectMapper.reader()
                    .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                    .readTree(input);
            require(node != null, "Missing JSON content: %s", entry.getName());
            return node;
        }
    }

    private <T> List<T> readList(ZipFile zip, ZipArchiveEntry entry,
                                 Class<T> type, String... requiredFields) throws IOException {
        var root = readJson(zip, entry);
        require(root.isArray(), "Expected JSON array: %s", entry.getName());
        var result = new ArrayList<T>();
        for (var item : root) {
            require(item.isObject(), "Invalid record in %s", entry.getName());
            requireFields(item, requiredFields);
            for (var field : requiredFields) {
                var value = item.path(field);
                if (value.isNull()) {
                    continue;
                }
                switch (field) {
                    case "periodIds", "rulerIds" ->
                            require(value.isArray(), "Invalid UUID array: %s", field);
                    case "order", "quantity" ->
                            require(value.isIntegralNumber() && value.canConvertToLong(),
                                    "Invalid integer: %s", field);
                    case "weight", "averageWeight", "diameter", "averageDiameter", "purchasePrice" ->
                            require(value.isNumber(), "Invalid numeric field: %s", field);
                    default -> require(value.isTextual(), "Invalid string field: %s", field);
                }
            }
            canonicalUuid(item.path("id").asText());
            for (var field : List.of("defaultRuler", "portraitFileId", "photoFileId", "mintMarkFileId")) {
                if (item.hasNonNull(field)) {
                    canonicalUuid(item.path(field).asText());
                }
            }
            for (String field : List.of("periodIds", "rulerIds")) {
                if (item.has(field)) {
                    var ids = item.path(field);
                    require(ids.isArray(), "Expected UUID array: %s", field);
                    var seen = new HashSet<UUID>();
                    for (var id : ids) {
                        require(id.isTextual() && seen.add(canonicalUuid(id.asText())),
                                "Invalid or duplicate UUID in %s", field);
                    }
                }
            }
            result.add(objectMapper.treeToValue(item, type));
        }
        return result;
    }

    private static void requireFields(JsonNode node, String... fields) {
        for (var field : fields) {
            require(node.has(field), "Missing JSON field: %s", field);
        }
    }

    private static UUID canonicalUuid(String value) {
        try {
            var id = UUID.fromString(value);
            require(id.toString().equals(value), "Non-canonical UUID: %s", value);
            return id;
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid UUID: %s", value);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static void checkLimit(long size, long limit, String label) {
        if (size > limit) {
            throw new BackupTooLargeException("%s exceeds configured limit", label);
        }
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

    private static void validateImageReference(
            UUID fileId,
            Map<UUID, ValidatedBackup.BackupFile> images,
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

    private static String normalizeName(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static void require(boolean valid, String message, Object... args) {
        if (!valid) {
            throw new BadRequestException(message, args);
        }
    }
}
