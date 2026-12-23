package com.rentora.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.web.ApiException;
import com.rentora.user.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

class DemoUnitTest {

    @Test
    void theDemoIsOffUnlessEnabled() {
        DemoService off = new DemoService(new DemoProperties(false, Duration.ofHours(2), 200, 5), mock(DemoSeeder.class),
                mock(SandboxPurge.class), mock(UserRepository.class), mock(JdbcClient.class), mock(TransactionTemplate.class),
                mock(RateLimiter.class), Clock.systemUTC(), new SimpleMeterRegistry());
        assertThatThrownBy(() -> off.start(DemoService.Role.TENANT, "203.0.113.9"))
                .isInstanceOf(ApiException.class).hasMessageContaining("isn't available");
        assertThat(off.enabled()).isFalse();
    }

    @Test
    void limitsAreChecked() {
        assertThatThrownBy(() -> new DemoProperties(true, Duration.ofMinutes(1), 200, 5)).hasMessageContaining("between");
        assertThatThrownBy(() -> new DemoProperties(true, Duration.ofDays(2), 200, 5)).hasMessageContaining("between");
        assertThatThrownBy(() -> new DemoProperties(true, Duration.ofHours(2), 0, 5)).hasMessageContaining("positive");
    }

    @Test
    void drawnPhotosAreRealJpegs() throws Exception {
        for (DemoImages.Subject subject : DemoImages.Subject.values()) {
            byte[] jpeg = DemoImages.photo(subject, new Color(0xE8, 0xDF, 0xCC));
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
            assertThat(image.getWidth()).isEqualTo(DemoImages.WIDTH);
            assertThat(image.getHeight()).isEqualTo(DemoImages.HEIGHT);
            assertThat(jpeg.length).isBetween(5_000, 400_000);
        }
    }

    @Test
    void thePurgeDeletesChildrenBeforeParentsAndOnlyInTheSandbox() {
        int claims = index("DELETE FROM settlement_claims");
        assertThat(claims).isLessThan(index("DELETE FROM repair_tickets")).isLessThan(index("DELETE FROM inspection_items"));
        assertThat(index("DELETE FROM journal_lines")).isLessThan(index("DELETE FROM journal_entries"));
        assertThat(index("DELETE FROM tenancies")).isLessThan(index("DELETE FROM properties"));
        assertThat(index("DELETE FROM users")).isLessThan(index("DELETE FROM demo_sandboxes"));
        assertThat(SandboxPurge.STATEMENTS).allSatisfy(sql -> assertThat(sql).contains(":s"));
    }

    private static int index(String prefix) {
        for (int i = 0; i < SandboxPurge.STATEMENTS.size(); i++) {
            if (SandboxPurge.STATEMENTS.get(i).startsWith(prefix)) {
                return i;
            }
        }
        throw new AssertionError("no statement " + prefix);
    }
}
