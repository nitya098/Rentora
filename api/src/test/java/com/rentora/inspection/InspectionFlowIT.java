package com.rentora.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.storage.PhotoUploads;
import com.rentora.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M3 acceptance: snapshot checklist, conditions, completion rules, photo evidence and access control. */
class InspectionFlowIT extends IntegrationTest {

    @Test
    void startingSnapshotsTheChecklistOnce() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);

        MvcResult started = start(asha, tenancy)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.summary.totalItems").value(38))
                .andExpect(jsonPath("$.summary.checkedItems").value(0))
                .andExpect(jsonPath("$.summary.startedByName").value("Asha Rao"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.rooms.length()").value(6))
                .andExpect(jsonPath("$.rooms[0].name").value("Entrance, meters and keys"))
                .andExpect(jsonPath("$.rooms[0].items[0].condition").value("NOT_CHECKED"))
                .andReturn();
        String inspection = JsonPath.read(json(started), "$.summary.id");

        start(asha, tenancy).andExpect(status().isConflict());

        // Editing the room list afterwards doesn't change what is being recorded.
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/rooms")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Study\",\"roomType\":\"STUDY\",\"withDefaultItems\":true}"))
                .andExpect(status().isCreated());
        mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.summary.totalItems").value(38));

        mvc.perform(get(base(tenancy)).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("MOVE_IN"));
    }

    @Test
    void completingRequiresEveryConditionAndNotesForProblems() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);
        List<String> items = itemIds(asha, tenancy, inspection);

        complete(asha, tenancy, inspection).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("38 items still need a condition."));

        for (String item : items) {
            record(asha, tenancy, inspection, item, "GOOD", null).andExpect(status().isOk());
        }
        record(asha, tenancy, inspection, items.get(3), "DAMAGED", "  ")
                .andExpect(jsonPath("$.condition").value("DAMAGED"))
                .andExpect(jsonPath("$.note").doesNotExist())
                .andExpect(jsonPath("$.updatedByName").value("Asha Rao"));
        complete(asha, tenancy, inspection).andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Notes needed"));

        record(asha, tenancy, inspection, items.get(3), "DAMAGED", "Crack near the hinge, about 5 cm").andExpect(status().isOk());
        complete(asha, tenancy, inspection).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("COMPLETED"))
                .andExpect(jsonPath("$.summary.completedByName").value("Asha Rao"))
                .andExpect(jsonPath("$.editable").value(false));

        record(asha, tenancy, inspection, items.get(0), "WORN", null).andExpect(status().isConflict());

        mvc.perform(post(base(tenancy) + "/" + inspection + "/reopen").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.summary.status").value("IN_PROGRESS"));

        List<String> actions = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + tenancy + "/activity")
                .header("Authorization", asha.bearer())).andReturn()), "$[*].action");
        assertThat(actions).contains("INSPECTION_STARTED", "INSPECTION_COMPLETED", "INSPECTION_REOPENED");
    }

    @Test
    void photosAreFingerprintedAndServedThroughExpiringLinks() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);
        String item = itemIds(asha, tenancy, inspection).get(0);
        byte[] jpeg = TestImages.jpeg(40, 30);

        MvcResult uploaded = upload(asha, tenancy, inspection, item, jpeg, "IMG_0001.jpg")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sha256").value(PhotoUploads.sha256(jpeg)))
                .andExpect(jsonPath("$.sizeBytes").value(jpeg.length))
                .andExpect(jsonPath("$.width").value(40))
                .andExpect(jsonPath("$.receivedAt").exists())
                .andExpect(jsonPath("$.uploadedByName").value("Asha Rao"))
                .andExpect(jsonPath("$.canDelete").value(true))
                .andReturn();
        String url = JsonPath.read(json(uploaded), "$.url");

        // The signed link works without a token and returns exactly the stored bytes.
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("ETag", "\"" + PhotoUploads.sha256(jpeg) + "\""))
                .andExpect(content().bytes(jpeg));

        // Tampered or missing signatures get a plain 404.
        mvc.perform(get(url.replaceAll("signature=[0-9a-f]{4}", "signature=0000"))).andExpect(status().isNotFound());
        mvc.perform(get(url.replaceAll("&signature=.*", ""))).andExpect(status().isBadRequest());

        mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.summary.photoCount").value(1))
                .andExpect(jsonPath("$.rooms[0].items[0].photos[0].sha256").value(PhotoUploads.sha256(jpeg)));
    }

    @Test
    void onlyRealImagesAreAccepted() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);
        String item = itemIds(asha, tenancy, inspection).get(0);

        upload(asha, tenancy, inspection, item, "hello".repeat(10).getBytes(), "photo.jpg")
                .andExpect(status().isUnsupportedMediaType());
        byte[] fakeJpeg = new byte[100];
        fakeJpeg[0] = (byte) 0xFF;
        fakeJpeg[1] = (byte) 0xD8;
        fakeJpeg[2] = (byte) 0xFF;
        upload(asha, tenancy, inspection, item, fakeJpeg, "photo.jpg").andExpect(status().isUnsupportedMediaType());
        upload(asha, tenancy, inspection, item, TestImages.png(10, 10), "screenshot.png").andExpect(status().isCreated());
        upload(asha, tenancy, inspection, item, TestImages.webpHeader(), "photo.webp")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.width").doesNotExist());
    }

    @Test
    void onlyTheUploaderCanRemoveAPhotoAndOnlyWhileInProgress() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String tenancy = createTenancy(asha);
        join(ravi, invite(asha, tenancy));
        String inspection = startAndGetId(ravi, tenancy);
        List<String> items = itemIds(asha, tenancy, inspection);
        String item = items.get(0);

        MvcResult uploaded = upload(asha, tenancy, inspection, item, TestImages.jpeg(20, 20), "a.jpg").andReturn();
        String photo = JsonPath.read(json(uploaded), "$.id");
        String url = JsonPath.read(json(uploaded), "$.url");
        String photoPath = base(tenancy) + "/" + inspection + "/items/" + item + "/photos/" + photo;

        mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", ravi.bearer()))
                .andExpect(jsonPath("$.rooms[0].items[0].photos[0].canDelete").value(false));
        mvc.perform(delete(photoPath).header("Authorization", ravi.bearer())).andExpect(status().isForbidden());

        mvc.perform(delete(photoPath).header("Authorization", asha.bearer())).andExpect(status().isNoContent());
        mvc.perform(get(url)).andExpect(status().isNotFound());

        for (String id : items) {
            record(ravi, tenancy, inspection, id, "GOOD", null);
        }
        complete(ravi, tenancy, inspection).andExpect(status().isOk());
        // Once complete, the completer can't add record photos; the reviewer's photos are marked as dispute evidence.
        upload(ravi, tenancy, inspection, item, TestImages.jpeg(20, 20), "late.jpg").andExpect(status().isConflict());
        upload(asha, tenancy, inspection, item, TestImages.jpeg(20, 20), "counter.jpg")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purpose").value("DISPUTE"));
    }

    @Test
    void itemsCanBeAddedDuringTheWalkthrough() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);

        mvc.perform(post(base(tenancy) + "/" + inspection + "/items")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomName\":\"Living room\",\"name\":\"Split AC\",\"category\":\"APPLIANCE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.totalItems").value(39))
                .andExpect(jsonPath("$.rooms[1].items[6].name").value("Split AC"));

        mvc.perform(post(base(tenancy) + "/" + inspection + "/items")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomName\":\"Garage\",\"name\":\"Car\",\"category\":\"OTHER\"}"))
                .andExpect(status().isNotFound());
    }

    /**
     * A phone uploads queued photos in the background while the person keeps recording conditions. Changes to
     * one inspection used to race on its version and fail with "Someone else changed this" (seen in the browser
     * tests as "Mark all as good" silently doing nothing). They now queue up and all succeed.
     */
    @Test
    void photosUploadingWhileConditionsAreRecordedDontConflict() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);
        List<String> items = itemIds(asha, tenancy, inspection);
        int rounds = 12;
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < rounds; i++) {
                String item = items.get(i % items.size());
                byte[] jpeg = TestImages.jpeg(40 + i, 30);
                String name = "IMG_" + i + ".jpg";
                results.add(pool.submit(() -> upload(asha, tenancy, inspection, items.get(0), jpeg, name).andReturn().getResponse().getStatus()));
                results.add(pool.submit(() -> record(asha, tenancy, inspection, item, "GOOD", null).andReturn().getResponse().getStatus()));
                results.add(pool.submit(() -> record(asha, tenancy, inspection, items.get(1), "WORN", "Scuffed").andReturn().getResponse().getStatus()));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : results) {
                statuses.add(f.get(60, TimeUnit.SECONDS));
            }
            assertThat(statuses).allMatch(code -> code == 200 || code == 201);
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.summary.photoCount").value(rounds));
    }

    @Test
    void outsidersCannotSeeOrTouchInspections() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser mallory = newUser("Mallory");
        String tenancy = createTenancy(asha);
        String inspection = startAndGetId(asha, tenancy);
        String item = itemIds(asha, tenancy, inspection).get(0);

        mvc.perform(get(base(tenancy)).header("Authorization", mallory.bearer())).andExpect(status().isNotFound());
        mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", mallory.bearer()))
                .andExpect(status().isNotFound());
        record(mallory, tenancy, inspection, item, "DAMAGED", "fake").andExpect(status().isNotFound());
        upload(mallory, tenancy, inspection, item, TestImages.jpeg(10, 10), "x.jpg").andExpect(status().isNotFound());
        start(mallory, tenancy).andExpect(status().isNotFound());

        // An inspection ID from one tenancy can't be reached through another tenancy the user does belong to.
        String malloryTenancy = createTenancy(mallory);
        mvc.perform(get(base(malloryTenancy) + "/" + inspection).header("Authorization", mallory.bearer()))
                .andExpect(status().isNotFound());
    }

    // ---- helpers ----

    private static String base(String tenancy) {
        return "/api/v1/tenancies/" + tenancy + "/inspections";
    }

    private ResultActions start(TestUser user, String tenancy) throws Exception {
        return mvc.perform(post(base(tenancy))
                .header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"MOVE_IN\"}"));
    }

    private String startAndGetId(TestUser user, String tenancy) throws Exception {
        return JsonPath.read(json(start(user, tenancy).andExpect(status().isCreated()).andReturn()), "$.summary.id");
    }

    private List<String> itemIds(TestUser user, String tenancy, String inspection) throws Exception {
        MvcResult result = mvc.perform(get(base(tenancy) + "/" + inspection).header("Authorization", user.bearer())).andReturn();
        return JsonPath.read(json(result), "$.rooms[*].items[*].id");
    }

    private ResultActions record(TestUser user, String tenancy, String inspection, String item, String condition,
            String note) throws Exception {
        String body = note == null
                ? "{\"condition\":\"" + condition + "\"}"
                : "{\"condition\":\"" + condition + "\",\"note\":\"" + note + "\"}";
        return mvc.perform(patch(base(tenancy) + "/" + inspection + "/items/" + item)
                .header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions complete(TestUser user, String tenancy, String inspection) throws Exception {
        return mvc.perform(post(base(tenancy) + "/" + inspection + "/complete").header("Authorization", user.bearer()));
    }

    private ResultActions upload(TestUser user, String tenancy, String inspection, String item, byte[] bytes,
            String filename) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, "image/jpeg", bytes);
        return mvc.perform(multipart(base(tenancy) + "/" + inspection + "/items/" + item + "/photos")
                .file(file)
                .header("Authorization", user.bearer()));
    }

    private String createTenancy(TestUser user) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":1,
                                   "startDate":"2027-02-01","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(json(result), "$.id");
    }

    private String invite(TestUser from, String tenancy) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites")
                        .header("Authorization", from.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"LANDLORD\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(json(result), "$.token");
    }

    private void join(TestUser user, String token) throws Exception {
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", user.bearer()))
                .andExpect(status().isOk());
    }
}
