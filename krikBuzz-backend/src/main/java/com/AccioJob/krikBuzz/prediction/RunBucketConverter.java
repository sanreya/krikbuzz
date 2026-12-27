package com.AccioJob.krikBuzz.prediction;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class RunBucketConverter implements AttributeConverter<RunBucket, String> {
    @Override public String convertToDatabaseColumn(RunBucket bucket) {
        return bucket == null ? null : bucket.label();
    }
    @Override public RunBucket convertToEntityAttribute(String value) {
        return value == null ? null : RunBucket.from(value);
    }
}
