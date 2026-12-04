package ug.go.nira.cancellation.cases;

import java.util.Map;

public final class MetaReader {
    private MetaReader() {}
    public static Map<String, Object> read(String json) { return ActionEngine.readMap(json); }
}
