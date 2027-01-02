package com.agent.parallel;

public record BoardGame(
        String title,
        int minPlayers,
        int maxPlayers,
        int playTime,
        String mechanism
) {}
