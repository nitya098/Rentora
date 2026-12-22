package com.rentora.verify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.common.security.Hashing;
import com.rentora.support.IntegrationTest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/** M10: every PDF carries a code; anyone can look it up, and the stored fingerprint matches the file. */
class VerifyFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void issuedReportsCanBeVerifiedPubliclyWithoutPersonalDetails() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String tenancy = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies").header("Authorization", asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"myRole":"TENANT","layout":"RK_1",
                         "property":{"nickname":"Verify 1RK","addressLine1":"9 Secret Street","city":"Mysuru","state":"Karnataka",
                           "pincode":"570001","propertyType":"APARTMENT"},
                         "terms":{"monthlyRentPaise":1000000,"securityDepositPaise":3000000,"rentDueDay":5,
                           "startDate":"2027-01-01","noticePeriodDays":30}}"""))
                .andExpect(status().isCreated()).andReturn()), "$.id");
        TestUser ravi = newUser("Ravi Kumar");
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites").header("Authorization", asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"LANDLORD\"}")).andReturn()), "$.token");
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/confirm").header("Authorization", ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"termsVersion\":1}")).andExpect(status().isOk());
        String inspection = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/inspections")
                .header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"MOVE_IN\"}"))
                .andExpect(status().isCreated()).andReturn()), "$.summary.id");

        var response = mvc.perform(get("/api/v1/tenancies/" + tenancy + "/inspections/" + inspection + "/report.pdf")
                .header("Authorization", asha.bearer())).andExpect(status().isOk()).andReturn().getResponse();
        byte[] pdf = response.getContentAsByteArray();
        String headerCode = response.getHeader("X-Rentora-Document-Code");
        String text;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            text = new PDFTextStripper().getText(document);
        }
        Matcher m = Pattern.compile("Verify ([0-9A-Z]{4})-([0-9A-Z]{4})-([0-9A-Z]{4})").matcher(text);
        assertThat(m.find()).as(text).isTrue();
        String code = m.group(1) + m.group(2) + m.group(3);
        assertThat(headerCode).isEqualTo(code);
        assertThat(text).contains("CHECK THIS COPY IS GENUINE").contains("/verify/" + code);

        // Anyone can look it up, without signing in, typing it however they like.
        String typed = (m.group(1) + "-" + m.group(2) + "-" + m.group(3)).toLowerCase();
        String body = mvc.perform(get("/api/v1/verify/" + typed)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.kind").value("Move-in inspection report"))
                .andExpect(jsonPath("$.title").value("Move-in inspection report (draft)"))
                .andExpect(jsonPath("$.city").value("Mysuru"))
                .andExpect(jsonPath("$.sha256").value(Hashing.sha256Hex(pdf)))
                .andExpect(jsonPath("$.sizeBytes").value(pdf.length))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("Asha", "Ravi", "Secret Street", "Verify 1RK", tenancy);

        // Every download is a new document with its own code.
        byte[] again = mvc.perform(get("/api/v1/tenancies/" + tenancy + "/inspections/" + inspection + "/report.pdf")
                .header("Authorization", ravi.bearer())).andReturn().getResponse().getContentAsByteArray();
        assertThat(Hashing.sha256Hex(again)).isNotEqualTo(Hashing.sha256Hex(pdf));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM issued_documents WHERE tenancy_id = ?::uuid", Integer.class, tenancy)).isEqualTo(2);

        mvc.perform(get("/api/v1/verify/ABCD-EFGH-JKMN")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/verify/not-a-code")).andExpect(status().isNotFound());
        // The register can't be rewritten to match a forged copy.
        assertThatThrownBy(() -> jdbc.update("UPDATE issued_documents SET sha256 = 'x' WHERE code = ?", code)).hasMessageContaining("append-only");
    }
}
