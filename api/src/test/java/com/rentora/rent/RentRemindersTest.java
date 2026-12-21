package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RentRemindersTest {

    private static final LocalDate DUE = LocalDate.of(2027, 3, 5);

    @Test
    void picksTheLatestStageThatHasStarted() {
        assertThat(RentReminders.stageFor(DUE, DUE.minusDays(4))).isNull();
        assertThat(RentReminders.stageFor(DUE, DUE.minusDays(3))).isEqualTo(ReminderStage.UPCOMING);
        assertThat(RentReminders.stageFor(DUE, DUE)).isEqualTo(ReminderStage.DUE);
        assertThat(RentReminders.stageFor(DUE, DUE.plusDays(4))).isEqualTo(ReminderStage.OVERDUE);
        assertThat(RentReminders.stageFor(DUE, DUE.plusDays(10))).isEqualTo(ReminderStage.FINAL_NOTICE);
    }

    @Test
    void staleStagesAreNotSentLate() {
        assertThat(RentReminders.stageFor(DUE, DUE.plusDays(17))).isEqualTo(ReminderStage.FINAL_NOTICE);
        assertThat(RentReminders.stageFor(DUE, DUE.plusDays(18))).isNull();
    }
}
