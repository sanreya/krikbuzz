package com.AccioJob.krikBuzz.chat;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Basic fallback for times when the AI provider cannot return a decision. */
final class LocalProfanityFilter {
    private static final Pattern PROFANITY = Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{N}])(?:fuck(?:ing|ed|er|ers|s)?|shit(?:ty|ting|s)?|"
            + "bitch(?:es|y)?|asshole(?:s)?|bastard(?:s)?|cunt(?:s)?|motherfucker(?:s)?)(?![\\p{L}\\p{N}])");

    private LocalProfanityFilter() {}

    static ModerationState review(String content) {
        String normalized = Normalizer.normalize(content, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\p{Cf}", "");
        return PROFANITY.matcher(normalized).find() ? ModerationState.BLOCKED : ModerationState.APPROVED;
    }
}
