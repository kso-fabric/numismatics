package cz.kso.fabric.numismatics.fixtures;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class BackupFixture {

    private BackupFixture() {
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final UUID PERIOD = id(101);
    public static final UUID SECOND_PERIOD = id(102);
    public static final UUID RULER = id(201);
    public static final UUID SECOND_RULER = id(202);
    public static final UUID COIN = id(301);
    public static final UUID SECOND_COIN = id(302);
    public static final UUID PORTRAIT = id(401);
    public static final UUID PHOTO = id(402);
    public static final UUID MINT_MARK = id(403);

    public static final UUID RULER_DIR = id(501);
    public static final UUID COIN_DIR = id(502);

    public static final String CREATED = "2024-01-02T03:04:05Z";
    public static final String UPDATED = "2024-02-03T04:05:06Z";

    private static UUID id(long number) {
        return new UUID(0L, number);
    }

    public static ObjectNode collection() {
        var root = MAPPER.createObjectNode();
        root.put("format", "fabric-numismatics");
        root.put("version", 3);
        root.put("serviceVersion", "1.0.0");
        root.put("exportedAt", UPDATED);

        var periods = root.putArray("periods");
        periods.add(period(PERIOD, "Alpha", 0));
        periods.add(period(SECOND_PERIOD, "Beta", 1));

        var rulers = root.putArray("rulers");
        var firstRuler = ruler(RULER, "Ferdinand");
        firstRuler.putArray("periodIds").add(PERIOD.toString()).add(SECOND_PERIOD.toString());
        rulers.add(firstRuler);
        rulers.add(ruler(SECOND_RULER, "Leopold"));

        var coins = root.putArray("coins");
        var firstCoin = coin(COIN, "Tolar", "Ag", 3);
        firstCoin.putArray("periodIds").add(PERIOD.toString()).add(SECOND_PERIOD.toString());
        firstCoin.putArray("rulerIds").add(RULER.toString()).add(SECOND_RULER.toString());
        firstCoin.put("mint", "Praha");
        firstCoin.put("notes", "Poznámka");
        firstCoin.put("purchasePrice", new java.math.BigDecimal("123.45"));
        firstCoin.put("averageWeight", new java.math.BigDecimal("28.5"));
        coins.add(firstCoin);

        var secondCoin = coin(SECOND_COIN, "Krejcar", "Cu", 0);
        secondCoin.putArray("periodIds").add(PERIOD.toString());
        secondCoin.putArray("rulerIds").add(RULER.toString());
        secondCoin.put("purchasePrice", 0);
        coins.add(secondCoin);

        root.putArray("files");
        return root;
    }

    public static ObjectNode withImages() {
        var root = collection();
        ((ObjectNode) root.get("rulers").get(0)).put("portraitFileId", PORTRAIT.toString());
        ((ObjectNode) root.get("coins").get(0)).put("photoFileId", PHOTO.toString());
        ((ObjectNode) root.get("coins").get(0)).put("mintMarkFileId", MINT_MARK.toString());
        var images = root.putArray("files");
        images.add(image(PORTRAIT));
        images.add(image(PHOTO));
        images.add(image(MINT_MARK));
        return root;
    }

    private static ObjectNode period(UUID id, String name, int order) {
        var node = entity(id);
        node.put("name", name);
        node.putNull("shortName");
        node.put("defaultMint", "Praha");
        node.put("defaultMetal", "Ag");
        node.put("defaultRuler", RULER.toString());
        node.putNull("defaultNominal");
        node.put("order", order);
        return node;
    }

    private static ObjectNode ruler(UUID id, String name) {
        var node = entity(id);
        node.put("name", name);
        node.putArray("periodIds");
        node.put("lifeSpan", "1578–1637");
        node.putNull("reign");
        node.putNull("monetaryReform");
        node.putNull("portraitFileId");
        return node;
    }

    private static ObjectNode coin(UUID id, String denomination, String metal, long quantity) {
        var node = entity(id);
        node.putArray("periodIds");
        node.putArray("rulerIds");
        node.put("denomination", denomination);
        node.put("metal", metal);
        node.put("quantity", quantity);

        // These are required nullable properties in CoinDTO.
        for (var field : new String[] {
                "fraction", "mintYear", "mint", "mintMaster", "mintMark",
                "catalogReference", "condition", "defectDescription",
                "prescribedFineness", "weight", "averageWeight", "diameter",
                "averageDiameter", "purchasePrice", "purchaseSource", "notes",
                "photoFileId", "mintMarkFileId"
        }) {
            node.putNull(field);
        }
        return node;
    }

    private static ObjectNode entity(UUID id) {
        var node = MAPPER.createObjectNode();
        node.put("id", id.toString());
        node.put("createdAt", CREATED);
        node.put("updatedAt", UPDATED);
        return node;
    }

    private static ObjectNode image(UUID id) {
        var node = MAPPER.createObjectNode();
        node.put("fileId", id.toString());
        node.put("contentType", "image/png");
        try {
            node.put("contentHash", ImageFixture.sha256());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        return node;
    }

    public static String path(UUID fileId) {
        return "media/" + (fileId.equals(PORTRAIT) ? RULER_DIR : COIN_DIR) + "/" + fileId;
    }

    public static Map<String, byte[]> entries(ObjectNode root) {
        var entries = new LinkedHashMap<String, byte[]>();
        var manifest = root.deepCopy();
        for (String file : new String[] {"periods", "rulers", "coins"}) {
            entries.put(file + ".json", encode(manifest.remove(file)));
        }
        entries.put("manifest.json", encode(manifest));
        entries.put("media/", new byte[0]);
        for (var file : root.path("files")) {
            var id = UUID.fromString(file.path("fileId").asText());
            entries.put(path(id), ImageFixture.bytes());
        }
        return entries;
    }

    private static byte[] encode(Object value) {
        try {
            return MAPPER.writeValueAsBytes(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static byte[] zip(ObjectNode root) {
        return zipEntries(entries(root));
    }

    public static byte[] zipEntries(Map<String, byte[]> entries) {
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output)) {
            for (var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return output.toByteArray();
    }
}
