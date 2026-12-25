package com.AccioJob.krikBuzz.live;

public record Ball(long seq, int innings, int over, int delivery, boolean legal,
                   int runs, boolean wicket, String batter, String bowler,
                   int total, int wickets, int legalBalls, String commentary, long createdAt,
                   int nextStriker, int nextPartner, String matchId) {
    public Ball(long seq, int innings, int over, int delivery, boolean legal,
                int runs, boolean wicket, String batter, String bowler, int total,
                int wickets, int legalBalls, String commentary, long createdAt,
                int nextStriker, int nextPartner) {
        this(seq, innings, over, delivery, legal, runs, wicket, batter, bowler, total,
                wickets, legalBalls, commentary, createdAt, nextStriker, nextPartner, "demo");
    }
    public Ball inMatch(String id, long sequence) {
        return new Ball(sequence, innings, over, delivery, legal, runs, wicket, batter, bowler,
                total, wickets, legalBalls, commentary, createdAt, nextStriker, nextPartner, id);
    }
}
