package com.AccioJob.krikBuzz.live;

import org.springframework.stereotype.Component;
import java.util.random.RandomGenerator;
import java.util.List;
import com.AccioJob.krikBuzz.Entity.Player;

/** Generates a synthetic T20 innings. Over and delivery numbers are one-based. */
@Component
public class BallGenerator {
    private static final String[][] BATTERS = {
            {"Aarav Rao", "Dev Shah", "Kabir Mehta", "Rohan Iyer", "Vihaan Patel", "Neil Saini", "Arjun Das", "Ishaan Roy", "Aman Khan", "Rahul Sen", "Vikram Gill"},
            {"Zain Ali", "Aditya Nair", "Farhan Mir", "Manav Joshi", "Sahil Verma", "Rehan Malik", "Kiran Bose", "Kabir Roy", "Nikhil Rao", "Ayan Das", "Irfan Sen"}
    };
    private final RandomGenerator random;
    public BallGenerator() { this(RandomGenerator.getDefault()); }
    BallGenerator(RandomGenerator random) { this.random = random; }

    public Ball next(Ball previous, long now) {
        boolean finished = previous != null && (previous.legalBalls() >= 120 || previous.wickets() >= 10);
        int innings = previous == null ? 1 : previous.innings() + (finished ? 1 : 0);
        String[] bowling = java.util.Arrays.copyOfRange(BATTERS[innings % 2], 7, 11);
        return next(previous, now, BATTERS[(innings - 1) % 2], bowling);
    }

    public Ball next(Ball previous, long now, List<Player> batting, List<Player> bowling) {
        return next(previous, now, batting.stream().map(Player::getName).toArray(String[]::new),
                bowling.stream().map(Player::getName).toArray(String[]::new));
    }

    private Ball next(Ball previous, long now, String[] batting, String[] bowling) {
        boolean finished = previous != null && (previous.legalBalls() >= 120 || previous.wickets() >= 10);
        int innings = previous == null ? 1 : previous.innings() + (finished ? 1 : 0);
        int legalBefore = previous == null || finished ? 0 : previous.legalBalls();
        int wicketsBefore = previous == null || finished ? 0 : previous.wickets();
        int totalBefore = previous == null || finished ? 0 : previous.total();
        int over = legalBefore / 6 + 1;
        int delivery = previous != null && !finished && previous.over() == over ? previous.delivery() + 1 : 1;
        boolean legal = random.nextInt(100) >= 5;
        boolean wicket = legal && random.nextInt(100) < 5;
        int roll = random.nextInt(100);
        int runs = !legal ? 1 : wicket ? 0 : roll < 30 ? 0 : roll < 62 ? 1 : roll < 76 ? 2 : roll < 91 ? 4 : 6;
        int striker = previous == null || finished ? 0 : previous.nextStriker();
        int partner = previous == null || finished ? 1 : previous.nextPartner();
        String batter = batting[striker];
        String bowler = bowling[(over - 1) % bowling.length];
        String commentary = !legal ? "Wide from " + bowler + "; an extra for the batting side."
                : wicket ? "Wicket! " + batter + " departs."
                : switch (runs) {
                    case 4 -> batter + " finds the boundary for four.";
                    case 6 -> batter + " clears the rope for six.";
                    case 0 -> bowler + " delivers a dot ball.";
                    default -> batter + " takes " + runs + (runs == 1 ? " run." : " runs.");
                };
        int nextStriker = wicket ? Math.min(wicketsBefore + 2, 10) : striker;
        int nextPartner = partner;
        if (legal && !wicket && runs % 2 == 1) {
            int swap = nextStriker; nextStriker = nextPartner; nextPartner = swap;
        }
        if (legal && (legalBefore + 1) % 6 == 0) {
            int swap = nextStriker; nextStriker = nextPartner; nextPartner = swap;
        }
        return new Ball(previous == null ? 1 : previous.seq() + 1, innings, over, delivery,
                legal, runs, wicket, batter, bowler, totalBefore + runs,
                wicketsBefore + (wicket ? 1 : 0), legalBefore + (legal ? 1 : 0), commentary, now,
                nextStriker, nextPartner);
    }
}
