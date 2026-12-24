package cz.kso.fabric.numismatics.fixtures;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.UUID;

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

    public static final String CREATED = "2024-01-02T03:04:05Z";
    public static final String UPDATED = "2024-02-03T04:05:06Z";

    private static UUID id(long number) {
        return new UUID(0L, number);
    }

    public static ObjectNode collection() {
        var root = MAPPER.createObjectNode();
        root.put("format", "fabric-numismatics");
        root.put("version", 1);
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

        root.putArray("images");
        return root;
    }

    public static ObjectNode withImages() {
        var root = collection();
        ((ObjectNode) root.get("rulers").get(0)).put("portraitFileId", PORTRAIT.toString());
        ((ObjectNode) root.get("coins").get(0)).put("photoFileId", PHOTO.toString());
        ((ObjectNode) root.get("coins").get(0)).put("mintMarkFileId", MINT_MARK.toString());
        var images = root.putArray("images");
        images.add(image(PORTRAIT, "portrait"));
        images.add(image(PHOTO, "coinPhoto"));
        images.add(image(MINT_MARK, "mintMark"));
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

    private static ObjectNode image(UUID id, String name) {
        var node = MAPPER.createObjectNode();
        node.put("fileId", id.toString());
        node.put("fileName", name);
        node.put("contentType", "image/png");
        node.put("contentBase64", ImageFixture.BASE64);
        return node;
    }
}
