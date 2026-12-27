package com.AccioJob.krikBuzz.live;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CommentarySelectionTest {
    @Test void queuesLegalDeliveriesAndExtras() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CommentaryWorker worker = new CommentaryWorker(jdbc, null, null, null, null, null, "configured", "model");
        for (boolean legal : new boolean[] {true, false}) {
            Ball ball = new Ball(1, 1, 1, 1, legal, 0, false, "Batter", "Bowler", 0, 0, 0, "Dot", 0, 0, 1);
            worker.enqueue(ball);
        }
        verify(jdbc, times(2)).update(eq("INSERT INTO commentary_jobs (seq,state,attempts,available_at) VALUES (?,'WAIT',0,?)"), eq(1L), anyLong());
    }
}
