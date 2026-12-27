package com.AccioJob.krikBuzz.chat;

public interface ChatModerator {
    ModerationState review(String content);
}
