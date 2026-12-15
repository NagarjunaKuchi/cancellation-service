package ug.go.nira.cancellation.e2e.support;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data factories. All identifiers start with E2E so test data is recognisable and can be cleaned up. */
public final class TestData {
    private TestData() {}
    private static final SecureRandom R = new SecureRandom();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private static String rnd(int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append(HEX[R.nextInt(16)]); return b.toString(); }

    public static String nin() { return "E2EN" + rnd(10); }        // 14 chars
    /** Identifier of an exact length (for boundary tests), still prefixed E2E and random. */
    public static String idOfLength(int n) { return ("E2E" + rnd(n)).substring(0, n); }
    public static String ain() { return "E2EA" + rnd(10); }

    public static byte[] pdf() { return ("%PDF-1.4\n% e2e sample " + rnd(8) + "\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1); }
    public static byte[] png() { return new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0}; }
    public static byte[] jpg() { return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0}; }

    /** Mandatory submission document categories, as defined by the running service (not hard-coded). */
    @SuppressWarnings("unchecked")
    public static List<String> mandatoryDocs(String stage, String idType) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> r : Api.refData(Users.SUBMITTER, "DOC_REQUIREMENT")) {
            Map<String, Object> meta = (Map<String, Object>) r.get("meta");
            if (meta == null || !stage.equals(meta.get("stage")) || !Boolean.TRUE.equals(meta.get("mandatory"))) continue;
            Object applies = meta.get("appliesTo");
            if (applies == null || "ALL".equals(applies) || idType.equals(applies)) out.add((String) r.get("code"));
        }
        return out;
    }

    public static List<String> uploadMandatory(String user, String idType) {
        List<String> ids = new ArrayList<>();
        for (String c : mandatoryDocs("SUBMISSION", idType)) ids.add(Api.uploadOk(user, c));
        return ids;
    }

    /** A valid create-case body; callers override single fields to build negative cases. */
    public static Map<String, Object> caseBody(String idType, String idValue, List<String> docs) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("idType", idType); b.put("idValue", idValue);
        b.put("reasonCode", Api.firstRef("STOPLIST_REASON"));
        b.put("requestingEntity", "CMI");
        b.put("contactEmail", "applicant@example.org"); b.put("contactCountryCode", "+256"); b.put("contactPhone", "700000000");
        b.put("documentIds", docs); b.put("termsAccepted", true);
        return b;
    }

    public static Map<String, Object> validNinBody(String user) {
        String nin = nin();
        return caseBody("NIN", nin, uploadMandatory(user, "NIN"));
    }
}
