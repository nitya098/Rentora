package com.rentora.agreement;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Runs the built-in reader over the evaluation set on every build, so a change that makes it worse fails
 * CI. The report is written to {@code target/agreement-eval/}.
 */
class RuleReaderEvalTest {

    @Test
    void builtInReaderOnTheDevelopmentSet() throws Exception {
        AgreementEval.Report report = AgreementEval.run("Built-in reader, development set", AgreementEval.load("expected"),
                clauses -> AgreementExplainer.verify(RuleReader.read(clauses), clauses));
        write("rules-development.md", report);
        assertThat(report.totals().termAccuracy()).as(report.markdown()).isGreaterThanOrEqualTo(0.95);
        assertThat(report.totals().invented()).as(report.markdown()).isZero();
        assertThat(report.totals().wrong()).as(report.markdown()).isZero();
        assertThat(report.totals().citationAccuracy()).as(report.markdown()).isEqualTo(1.0);
        assertThat(report.totals().verifiedRate()).as(report.markdown()).isEqualTo(1.0);
        assertThat(report.totals().watchPrecision()).as(report.markdown()).isGreaterThanOrEqualTo(0.9);
        assertThat(report.totals().watchRecall()).as(report.markdown()).isGreaterThanOrEqualTo(0.9);
    }

    /** Written after the rules were finished; reported as measured, and guarded only against getting worse. */
    @Test
    void builtInReaderOnTheHeldOutSet() throws Exception {
        AgreementEval.Report report = AgreementEval.run("Built-in reader, held-out set", AgreementEval.load("held-out"),
                clauses -> AgreementExplainer.verify(RuleReader.read(clauses), clauses));
        write("rules-held-out.md", report);
        // Misses are expected here (that's what the AI reading is for); wrong or invented values are not.
        assertThat(report.totals().wrong()).as(report.markdown()).isZero();
        assertThat(report.totals().invented()).as(report.markdown()).isZero();
        assertThat(report.totals().termAccuracy()).as(report.markdown()).isGreaterThanOrEqualTo(0.9);
        assertThat(report.totals().citationAccuracy()).as(report.markdown()).isEqualTo(1.0);
    }

    static void write(String name, AgreementEval.Report report) throws Exception {
        Path dir = Path.of("target", "agreement-eval");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(name), report.markdown());
    }
}
