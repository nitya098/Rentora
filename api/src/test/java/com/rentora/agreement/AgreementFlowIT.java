package com.rentora.agreement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.ai.ChatModel.AiException;
import com.rentora.ai.ChatModel.ChatReply;
import com.rentora.support.IntegrationTest;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/** M8 acceptance: agreement upload, explanation with citations, comparison with Rentora's record, questions. */
class AgreementFlowIT extends IntegrationTest {

    /** Matches the tenancy below except the deposit (₹72,000 here, ₹54,000 in Rentora). */
    static final List<String> AGREEMENT = List.of(
            "RENTAL AGREEMENT",
            "",
            "This agreement is made at Bengaluru between Mr. Ravi Kumar (the Owner), phone 98450 12345,",
            "and Ms. Asha Rao (the Tenant) for flat 12, 4th Cross, Koramangala, Bengaluru 560034.",
            "",
            "1. The tenancy shall be for a period of three months commencing from 1st February 2027.",
            "",
            "2. The Tenant shall pay a monthly rent of Rs. 18,000/- on or before the 1st of every month.",
            "",
            "3. The Tenant has paid a security deposit of Rs. 72,000/-, which shall be refunded within",
            "15 days of vacating after deducting any dues.",
            "",
            "4. At the time of vacating, the Tenant shall bear the cost of painting, which shall be",
            "deducted from the security deposit.",
            "",
            "5. Either party may terminate this agreement by giving one month's notice in writing.",
            "",
            "6. The Tenant shall pay the electricity charges as per the meter reading.");

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${rentora.storage.filesystem.root}")
    private Path storageRoot;

    @Test
    void agreementIsReadExplainedComparedAndQuestioned() throws Exception {
        Scenario s = activeTenancy();
        agreement(s.asha, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.document").value(nullValue()))
                .andExpect(jsonPath("$.actions.upload").value(true))
                .andExpect(jsonPath("$.ai.enabled").value(false));

        // Only real, readable PDFs.
        upload(s.asha, s, "agreement.pdf", "not a pdf".getBytes()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("That file isn't a PDF."));
        upload(s.asha, s, "scan.pdf", pdf(List.of(""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("looks like a scan")));
        upload(s.stranger, s, "agreement.pdf", pdf(AGREEMENT)).andExpect(status().isNotFound());

        byte[] file = pdf(AGREEMENT);
        upload(s.asha, s, "../Signed agreement.pdf", file).andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.fileName").value("Signed agreement.pdf"))
                .andExpect(jsonPath("$.document.source").value("PDF"))
                .andExpect(jsonPath("$.document.uploadedBy").value("Asha Rao"))
                .andExpect(jsonPath("$.clauses[1].label").value("Clause 1"))
                .andExpect(jsonPath("$.clauses[1].text").value(containsString("three months commencing from 1st February 2027")))
                // Line breaks inside a clause are joined back into one passage.
                .andExpect(jsonPath("$.clauses[3].text").value(containsString("refunded within 15 days of vacating")))
                .andExpect(jsonPath("$.analysis").value(nullValue()));
        byte[] downloaded = mvc.perform(get(base(s) + "/agreement/file").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(downloaded).isEqualTo(file);

        // Explained by the built-in reader (no AI configured), with citations and a comparison with Rentora.
        analyze(s.ravi, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis.engine").value("rules"))
                .andExpect(jsonPath("$.analysis.requestedBy").value("Ravi Kumar"))
                .andExpect(jsonPath("$.analysis.terms[?(@.key=='MONTHLY_RENT')].value").value(hasItem("₹18,000")))
                .andExpect(jsonPath("$.analysis.terms[?(@.key=='MONTHLY_RENT')].citations[0]").value(hasItem(3)))
                .andExpect(jsonPath("$.analysis.terms[*].verified").value(everyItem(Matchers.is(true))))
                .andExpect(jsonPath("$.analysis.watchOuts[*].code").value(hasItem("MOVE_OUT_CHARGES")))
                .andExpect(jsonPath("$.comparison[?(@.key=='MONTHLY_RENT')].status").value(hasItem("MATCH")))
                .andExpect(jsonPath("$.comparison[?(@.key=='SECURITY_DEPOSIT')].status").value(hasItem("DIFFERS")))
                .andExpect(jsonPath("$.comparison[?(@.key=='SECURITY_DEPOSIT')].agreement").value(hasItem("₹72,000")))
                .andExpect(jsonPath("$.comparison[?(@.key=='SECURITY_DEPOSIT')].rentora").value(hasItem("₹54,000")))
                .andExpect(jsonPath("$.comparison[?(@.key=='START_DATE')].status").value(hasItem("MATCH")))
                .andExpect(jsonPath("$.comparison[?(@.key=='DURATION')].status").value(hasItem("MATCH")))
                .andExpect(jsonPath("$.comparison[?(@.key=='NOTICE_PERIOD')].status").value(hasItem("MATCH")))
                .andExpect(jsonPath("$.comparison[?(@.key=='RENT_DUE_DAY')].status").value(hasItem("MATCH")));
        agreement(s.asha, s).andExpect(jsonPath("$.analysis.engine").value("rules"));

        // Without AI, a question gets the clauses most likely to answer it.
        ask(s.asha, s, "Will I have to pay for painting when I move out?").andExpect(status().isCreated())
                .andExpect(jsonPath("$.answered").value(false))
                .andExpect(jsonPath("$.relevant").value(hasItem(5)));

        // With an AI model: its reading is verified and merged, and personal details never reach it.
        when(chatModel.enabled()).thenReturn(true);
        when(chatModel.model()).thenReturn("test-model");
        when(chatModel.providerName()).thenReturn("Test AI");
        when(chatModel.complete(anyString(), anyString())).thenAnswer(call -> {
            String system = call.getArgument(0);
            String user = call.getArgument(1);
            assertThat(user).doesNotContain("98450 12345");
            if (system.contains("answer a tenant's or landlord's question")) {
                return new ChatReply("""
                        {"answered":true,"answer":"Yes. You pay for painting and it is deducted from your deposit.","citations":[5],
                         "evidence":"the Tenant shall bear the cost of painting"}""", "test-model", 300, 40, 900);
            }
            assertThat(user).contains("[PHONE]");
            return new ChatReply("""
                    {"summary":[{"text":"Rent is ₹18,000 a month, due by the 1st.","citations":[3],"evidence":"monthly rent of Rs. 18,000/-"},
                                {"text":"You get the deposit back within 15 days.","citations":[4],"evidence":"refunded within 15 days of vacating"}],
                     "terms":[{"key":"MONTHLY_RENT","value":18000,"summary":"₹18,000 a month.","citations":[3],"evidence":"monthly rent of Rs. 18,000/-"},
                              {"key":"LOCK_IN","value":3,"summary":"Three month lock-in.","citations":[2],"evidence":"lock-in of three months"}],
                     "watchOuts":[{"code":"MOVE_OUT_CHARGES","title":"Painting at move-out","explanation":"Painting comes out of the deposit.",
                                   "severity":"CAUTION","citations":[5],"evidence":"the Tenant shall bear the cost of painting"}],
                     "notes":["There is no clause about pets."]}""", "test-model-001", 2000, 400, 4200);
        });
        agreement(s.asha, s).andExpect(jsonPath("$.ai.enabled").value(true)).andExpect(jsonPath("$.ai.providerName").value("Test AI"));
        analyze(s.asha, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis.engine").value("ai"))
                .andExpect(jsonPath("$.analysis.model").value("test-model-001"))
                .andExpect(jsonPath("$.analysis.summary[0].verified").value(true))
                .andExpect(jsonPath("$.analysis.terms[?(@.key=='LOCK_IN')].verified").value(hasItem(false)))
                .andExpect(jsonPath("$.analysis.terms[?(@.key=='SECURITY_DEPOSIT')].verified").value(hasItem(true)))
                .andExpect(jsonPath("$.analysis.notes").value(hasItem("There is no clause about pets.")));
        ask(s.asha, s, "Will I have to pay for painting?").andExpect(status().isCreated())
                .andExpect(jsonPath("$.answered").value(true))
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.citations[0]").value(5));
        // Questions are private to whoever asked them.
        agreement(s.asha, s).andExpect(jsonPath("$.questions.length()").value(2));
        agreement(s.ravi, s).andExpect(jsonPath("$.questions.length()").value(0));

        // If the AI fails, the built-in reading is returned with a note.
        Mockito.doThrow(new AiException("down", null)).when(chatModel).complete(anyString(), anyString());
        analyze(s.ravi, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis.engine").value("rules"))
                .andExpect(jsonPath("$.analysis.notes[0]").value(AgreementExplainer.AI_UNAVAILABLE));

        // Explanations are rate limited per tenancy (10 a day with AI; 3 used so far).
        for (int i = 0; i < 7; i++) {
            analyze(s.ravi, s).andExpect(status().isOk());
        }
        analyze(s.ravi, s).andExpect(status().isTooManyRequests());
    }

    @Test
    void pastedTextReplacesAndOnlyTheUploaderRemoves() throws Exception {
        Scenario s = activeTenancy();
        upload(s.asha, s, "agreement.pdf", pdf(AGREEMENT)).andExpect(status().isCreated());
        analyze(s.asha, s).andExpect(status().isOk());
        String key = jdbc.queryForObject("SELECT storage_key FROM agreement_documents WHERE tenancy_id = ?::uuid", String.class, s.tenancy);
        assertThat(Files.exists(storageRoot.resolve(key))).isTrue();

        paste(s.ravi, s, "short").andExpect(status().isBadRequest());
        paste(s.ravi, s, String.join("\n", AGREEMENT).replace("Rs. 72,000/-", "Rs. 54,000/-")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.source").value("TEXT"))
                .andExpect(jsonPath("$.document.hasFile").value(false))
                .andExpect(jsonPath("$.document.uploadedBy").value("Ravi Kumar"))
                .andExpect(jsonPath("$.analysis").value(nullValue()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agreement_documents WHERE tenancy_id = ?::uuid", Integer.class, s.tenancy)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agreement_analyses a JOIN agreement_documents d ON d.id = a.document_id "
                + "WHERE d.tenancy_id = ?::uuid", Integer.class, s.tenancy)).isZero();
        assertThat(Files.exists(storageRoot.resolve(key))).isFalse();
        assertThat(key).startsWith("agreements/" + s.tenancy + "/");
        mvc.perform(get(base(s) + "/agreement/file").header("Authorization", s.asha.bearer())).andExpect(status().isNotFound());
        analyze(s.asha, s).andExpect(jsonPath("$.comparison[?(@.key=='SECURITY_DEPOSIT')].status").value(hasItem("MATCH")))
                .andExpect(jsonPath("$.comparison[*].status").value(not(hasItem("DIFFERS"))));

        mvc.perform(delete(base(s) + "/agreement").header("Authorization", s.asha.bearer())).andExpect(status().isForbidden());
        mvc.perform(delete(base(s) + "/agreement").header("Authorization", s.ravi.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.document").value(nullValue()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agreement_documents WHERE tenancy_id = ?::uuid", Integer.class, s.tenancy)).isZero();
        analyze(s.asha, s).andExpect(status().isNotFound());

        // A closed tenancy's agreement can be read and questioned, not changed.
        upload(s.asha, s, "agreement.pdf", pdf(AGREEMENT)).andExpect(status().isCreated());
        jdbc.update("UPDATE tenancies SET status = 'ENDED' WHERE id = ?::uuid", s.tenancy);
        agreement(s.asha, s).andExpect(jsonPath("$.actions.upload").value(false)).andExpect(jsonPath("$.actions.delete").value(false))
                .andExpect(jsonPath("$.actions.analyze").value(true));
        upload(s.asha, s, "agreement.pdf", pdf(AGREEMENT)).andExpect(status().isConflict());
        analyze(s.asha, s).andExpect(status().isOk());
        ask(s.ravi, s, "How much notice?").andExpect(status().isCreated());
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, TestUser stranger, String tenancy) {}

    private static String base(Scenario s) {
        return "/api/v1/tenancies/" + s.tenancy;
    }

    private ResultActions agreement(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s) + "/agreement").header("Authorization", user.bearer()));
    }

    private ResultActions upload(TestUser user, Scenario s, String name, byte[] bytes) throws Exception {
        return mvc.perform(multipart(base(s) + "/agreement").file(new MockMultipartFile("file", name, "application/pdf", bytes))
                .header("Authorization", user.bearer()));
    }

    private ResultActions paste(TestUser user, Scenario s, String text) throws Exception {
        String body = new JsonMapper().writeValueAsString(Map.of("title", "Typed copy", "text", text));
        return mvc.perform(post(base(s) + "/agreement/text").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions analyze(TestUser user, Scenario s) throws Exception {
        return mvc.perform(post(base(s) + "/agreement/analysis").header("Authorization", user.bearer()));
    }

    private ResultActions ask(TestUser user, Scenario s, String question) throws Exception {
        return mvc.perform(post(base(s) + "/agreement/questions").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"" + question + "\"}"));
    }

    static byte[] pdf(List<String> lines) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                content.setLeading(14);
                content.newLineAtOffset(50, 740);
                for (String line : lines) {
                    content.showText(line);
                    content.newLine();
                }
                content.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    /** ₹18,000 a month due on the 1st, ₹54,000 deposit, 1 Feb to 30 Apr 2027, 30 days' notice. */
    private Scenario activeTenancy() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        TestUser stranger = newUser("Someone Else");
        MvcResult created = mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":1,
                                   "startDate":"2027-02-01","endDate":"2027-04-30","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String tenancy = JsonPath.read(json(created), "$.id");
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites")
                .header("Authorization", asha.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"LANDLORD\"}")).andReturn()), "$.token");
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/confirm").header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"termsVersion\":1}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return new Scenario(asha, ravi, stranger, tenancy);
    }
}
