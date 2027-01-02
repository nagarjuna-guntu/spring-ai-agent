package com.agent.graph.stage4;

public record BoardGame(
        String title,
        int minPlayers,
        int maxPlayers,
        int playTime,
        String mechanism
) {}
