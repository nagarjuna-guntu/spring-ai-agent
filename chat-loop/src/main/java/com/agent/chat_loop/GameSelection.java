package com.agent.chat_loop;

public record GameSelection(
        String title,
        int playerCount,
        int estimatedPlayTimeMinutes,
        String reason
) {}
