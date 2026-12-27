package com.AccioJob.krikBuzz.prediction;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum RunBucket {
    LOW("0-5"), MEDIUM("6-10"), HIGH("11+");
    private final String label;
    RunBucket(String label) { this.label = label; }
    @JsonValue public String label() { return label; }
    @JsonCreator public static RunBucket from(String value) {
        for (RunBucket bucket : values())
            if (bucket.label.equals(value) || bucket.name().equals(value)) return bucket;
        throw new IllegalArgumentException("Unknown run bucket");
    }
    public static RunBucket of(int runs) { return runs <= 5 ? LOW : runs <= 10 ? MEDIUM : HIGH; }
    public int pointsFor(RunBucket actual) {
        int distance = Math.abs(ordinal() - actual.ordinal());
        return distance == 0 ? 10 : distance == 1 ? 3 : 0;
    }
}

