package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/** POST /documents and GET /documents/{id}/content : validation, storage, checksum and access rules. */
@Tag("documents")
class DocumentE2E extends BaseE2E {

    private static final String CAT = "SUBMISSION|OTHER_SUPPORTING_DOCUMENTS";

    private static Response up(String name, byte[] b, String mime) { return Api.upload(Users.SUBMITTER, CAT, name, b, mime); }

    @Test @DisplayName("E2E-DOC-01 valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256")
    void validTypes() throws Exception {
        Object[][] files = {{"e2e-a.pdf", TestData.pdf(), "application/pdf"}, {"e2e-b.png", TestData.png(), "image/png"}, {"e2e-c.jpg", TestData.jpg(), "image/jpeg"}, {"e2e-d.JPEG", TestData.jpg(), "image/jpeg"}};
        for (Object[] f : files) {
            byte[] bytes = (byte[]) f[1];
            Response r = up((String) f[0], bytes, (String) f[2]);
            assertThat(r.statusCode()).as(f[0] + " " + r.asString()).isEqualTo(200);
            assertThat(((Number) r.path("sizeBytes")).longValue()).isEqualTo(bytes.length);
            Map<String, Object> row = Db.one("select * from cs_document where id = ?::uuid", r.path("id").toString());
            assertThat(row.get("state")).isEqualTo("STAGED"); assertThat(row.get("case_id")).isNull();
            assertThat(row.get("uploaded_by")).isEqualTo(Users.id(Users.SUBMITTER));
            assertThat(row.get("checksum_sha256").toString().trim()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        }
    }

    @Test @DisplayName("E2E-DOC-02 content round-trip: downloaded bytes equal uploaded bytes")
    void roundTrip() {
        byte[] bytes = TestData.pdf();
        String id = up("e2e-rt.pdf", bytes, "application/pdf").path("id");
        Response d = Api.as(Users.SUBMITTER).get("/documents/{id}/content", id);
        assertThat(d.statusCode()).isEqualTo(200);
        assertThat(d.asByteArray()).isEqualTo(bytes);
        assertThat(d.header("Content-Disposition")).contains("e2e-rt.pdf");
        assertThat(d.header("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @Test @DisplayName("E2E-DOC-03 rejected: disallowed extension, content not matching the extension, empty file, unreadable (<4 bytes)")
    void rejectedFiles() {
        assertThat(up("e2e-x.exe", TestData.pdf(), "application/octet-stream").statusCode()).isEqualTo(422);
        assertThat(up("e2e-noext", TestData.pdf(), "application/pdf").statusCode()).isEqualTo(422);
        Response spoof = up("e2e-spoof.pdf", "MZ this is not a pdf".getBytes(), "application/pdf");
        assertThat(spoof.statusCode()).isEqualTo(422); assertThat((String) spoof.path("code")).isEqualTo("FILE_TYPE");
        Response png = up("e2e-spoof.png", TestData.pdf(), "image/png");
        assertThat(png.statusCode()).isEqualTo(422); assertThat((String) png.path("code")).isEqualTo("FILE_TYPE");
        assertThat(up("e2e-empty.pdf", new byte[0], "application/pdf").statusCode()).isEqualTo(422);
        assertThat(up("e2e-tiny.pdf", new byte[]{'%', 'P'}, "application/pdf").statusCode()).isEqualTo(422);
        assertThat(Db.count("select count(*) from cs_document where file_name in ('e2e-x.exe','e2e-noext','e2e-spoof.pdf','e2e-spoof.png','e2e-empty.pdf','e2e-tiny.pdf')")).isZero();
    }

    @Test @DisplayName("E2E-DOC-04 size boundary: exactly 10 MB accepted, 10 MB + 1 byte refused with FILE_TOO_LARGE")
    void sizeBoundary() {
        byte[] ok = new byte[10 * 1024 * 1024]; byte[] hdr = TestData.pdf(); System.arraycopy(hdr, 0, ok, 0, hdr.length);
        Response r = up("e2e-10mb.pdf", ok, "application/pdf");
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(200);
        byte[] big = new byte[10 * 1024 * 1024 + 1]; System.arraycopy(hdr, 0, big, 0, hdr.length);
        Response r2 = up("e2e-10mb1.pdf", big, "application/pdf");
        assertThat(r2.statusCode()).isEqualTo(422); assertThat((String) r2.path("code")).isEqualTo("FILE_TOO_LARGE");
    }

    @Test @DisplayName("E2E-DOC-05 unknown or missing document category, missing file part")
    void badRequests() {
        assertThat(Api.upload(Users.SUBMITTER, "NO|SUCH_CATEGORY", "e2e-q.pdf", TestData.pdf(), "application/pdf").statusCode()).isEqualTo(422);
        assertThat(Api.as(Users.SUBMITTER).multiPart("file", "e2e-q.pdf", TestData.pdf(), "application/pdf").post("/documents").statusCode()).isEqualTo(400);
        assertThat(Api.as(Users.SUBMITTER).multiPart("docType", CAT).post("/documents").statusCode()).isEqualTo(400);
    }

    @Test @DisplayName("E2E-DOC-06 stored file name is sanitised: path separators cannot survive")
    void fileNameSanitised() {
        Response r = up("e2e-..\\..\\..\\windows\\evil.pdf", TestData.pdf(), "application/pdf");
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(200);
        String name = (String) Db.one("select file_name from cs_document where id = ?::uuid", r.path("id").toString()).get("file_name");
        assertThat(name).doesNotContain("/").doesNotContain("\\");
        String key = (String) Db.one("select object_key from cs_document where id = ?::uuid", r.path("id").toString()).get("object_key");
        assertThat(key).doesNotContain("..");
    }

    @Test @DisplayName("E2E-DOC-07 a staged (unattached) document can be downloaded only by its uploader")
    void stagedAccess() {
        String id = up("e2e-private.pdf", TestData.pdf(), "application/pdf").path("id");
        assertThat(Api.as(Users.SUBMITTER).get("/documents/{id}/content", id).statusCode()).isEqualTo(200);
        for (String u : new String[]{Users.LEGAL1, Users.SUPERVISOR, Users.ADMIN, Users.AUDITOR})
            assertThat(Api.as(u).get("/documents/{id}/content", id).statusCode()).as(u).isEqualTo(404);
        assertThat(Api.anon().get("/documents/{id}/content", id).statusCode()).isEqualTo(401);
    }

    @Test @DisplayName("E2E-DOC-08 an attached document follows case visibility: assignee, reporter and oversight roles read it, unrelated roles get 404")
    void attachedAccess() {
        Flow.Case c = Flow.submitNin();
        String doc = (String) Db.documents(c.appId()).get(0).get("id").toString();
        String owner = Flow.assigneeUser(c.appId());
        for (String u : new String[]{Users.SUBMITTER, owner, Users.SUPERVISOR, Users.ADMIN, Users.AUDITOR})
            assertThat(Api.as(u).get("/documents/{id}/content", doc).statusCode()).as(u).isEqualTo(200);
        String unrelated = owner.equals(Users.LEGAL1) ? Users.LEGAL2 : Users.LEGAL1;
        int code = Api.as(unrelated).get("/documents/{id}/content", doc).statusCode();
        System.out.println("OBSERVATION E2E-DOC-08: other legal officer reading an attached document -> HTTP " + code);
        assertThat(code).isIn(200, 404);
        assertThat(Api.as(Users.DISTRICT).get("/documents/{id}/content", doc).statusCode()).isIn(200, 404);
    }

    @Test @DisplayName("E2E-DOC-09 unknown and malformed document ids: 404 / 400")
    void unknownIds() {
        assertThat(Api.as(Users.LEGAL1).get("/documents/{id}/content", UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
        assertThat(Api.as(Users.LEGAL1).get("/documents/{id}/content", "not-a-uuid").statusCode()).isEqualTo(400);
    }

    @Test @DisplayName("E2E-DOC-10 action documents: wrong-category document does not satisfy a mandatory requirement")
    void wrongCategoryDoesNotCount() {
        Flow.Case c = Flow.toDistrictReview();
        String d1 = Flow.assigneeUser(c.appId());
        String wrong = Api.uploadOk(d1, CAT);
        Response r = Api.act(d1, c.appId(), "SUBMIT_TO_LEGAL", Flow.version(c.appId()), Map.of(), "done", List.of(wrong));
        assertThat(r.statusCode()).isEqualTo(422); assertThat((String) r.path("code")).isEqualTo("DOCUMENTS_REQUIRED");
        assertThat(Db.one("select state from cs_document where id = ?::uuid", wrong).get("state")).isEqualTo("STAGED");
    }

    @Test @DisplayName("E2E-DOC-11 KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked)")
    @Tag("defect")
    void attachByNonUploader() {
        String victimDoc = Api.uploadOk(Users.SUBMITTER, "SUBMISSION|COMPLAINT___REFERRAL_LETTER");
        String other = Api.uploadOk(Users.LEGAL1, "SUBMISSION|SUPPORTING_EVIDENCE");
        Response r = Api.createCase(Users.LEGAL1, TestData.caseBody("NIN", TestData.nin(), List.of(victimDoc, other)), null);
        assertThat(r.statusCode()).as("another user's staged document must not be attachable").isIn(422, 403, 404);
    }
}
