package com.rentora.verify;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.config.RentoraProperties;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class IssuedDocumentsTest {

    @Test
    void codesAreRandomUnambiguousAndForgivingToType() {
        RentoraProperties app = Mockito.mock(RentoraProperties.class);
        Mockito.when(app.webUrl()).thenReturn("https://rentora.app/");
        IssuedDocuments docs = new IssuedDocuments(null, app, Clock.systemUTC());
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            var v = docs.newVerification();
            assertThat(v.code()).hasSize(12).matches("[0-9A-HJKMNP-TV-Z]{12}");
            assertThat(v.url()).isEqualTo("https://rentora.app/verify/" + v.code());
            assertThat(v.display()).matches("\\w{4}-\\w{4}-\\w{4}");
            seen.add(v.code());
        }
        assertThat(seen).hasSize(1000);
        assertThat(IssuedDocuments.normalize("abcd-efgh-o1il")).contains("ABCDEFGH0111");
        assertThat(IssuedDocuments.normalize(" ABCD EFGH JKMN ")).contains("ABCDEFGHJKMN");
        assertThat(IssuedDocuments.normalize("ABCD-EFGH-JKM")).isEmpty();
        assertThat(IssuedDocuments.normalize("ABCD-EFGH-JKMU")).isEmpty();
        assertThat(IssuedDocuments.normalize("'; DROP TABLE x;--")).isEmpty();
    }
}
