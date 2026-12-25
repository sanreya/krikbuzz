package com.AccioJob.krikBuzz.live;

import org.junit.jupiter.api.Test;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class BallGeneratorTest {
    @Test void generatesContinuousLegalScoresAndRestartsInnings() {
        BallGenerator generator = new BallGenerator(new Random(42));
        Ball previous = null;
        boolean sawWide = false, sawWicket = false, sawNewInnings = false;
        for (int i = 1; i <= 10000; i++) {
            Ball ball = generator.next(previous, i);
            boolean reset = previous == null || previous.legalBalls() == 120 || previous.wickets() == 10;
            int legalBefore = reset ? 0 : previous.legalBalls();
            int runsBefore = reset ? 0 : previous.total();
            int wicketsBefore = reset ? 0 : previous.wickets();
            assertEquals(i, ball.seq());
            assertEquals(legalBefore / 6 + 1, ball.over());
            assertEquals(legalBefore + (ball.legal() ? 1 : 0), ball.legalBalls());
            assertEquals(runsBefore + ball.runs(), ball.total());
            assertEquals(wicketsBefore + (ball.wicket() ? 1 : 0), ball.wickets());
            if (!ball.legal()) { sawWide = true; assertEquals(1, ball.runs()); assertFalse(ball.wicket()); }
            if (ball.wicket()) { sawWicket = true; assertTrue(ball.legal()); }
            if (reset && previous != null) {
                sawNewInnings = true;
                assertEquals(previous.innings() + 1, ball.innings());
            }
            if (!reset) assertEquals(previous.innings(), ball.innings());
            previous = ball;
        }
        assertTrue(sawWide && sawWicket && sawNewInnings);
    }
}
