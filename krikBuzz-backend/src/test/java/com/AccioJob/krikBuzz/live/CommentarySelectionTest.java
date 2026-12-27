package com.AccioJob.krikBuzz.live;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommentarySelectionTest {
    private Ball ball(int legalBalls, boolean legal) {
        return new Ball(legalBalls + 1, 1, (Math.max(1, legalBalls) - 1) / 6 + 1, 1,
                legal, 0, false, "Batter", "Bowler", 0, 0, legalBalls, "Dot", 0, 0, 1);
    }

    @Test void selectsThreeLegalDeliveriesPerCompleteOver() {
        for (int over = 0; over < 20; over++) {
            for (int position = 1; position <= 6; position++) {
                int count = over * 6 + position;
                assertEquals(position % 2 == 0, CommentaryWorker.selected(ball(count, true)));
                assertFalse(CommentaryWorker.selected(ball(count, false)));
            }
        }
        assertFalse(CommentaryWorker.selected(ball(0, false)));
    }
}
