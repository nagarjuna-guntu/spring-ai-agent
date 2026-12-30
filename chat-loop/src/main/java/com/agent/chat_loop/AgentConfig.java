package com.agent.chat_loop;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class AgentConfig {

    @Bean
    Agent<String, String> boardGameAgent(
            ChatClient.Builder chatClientBuilder, SessionService sessionService) {
        var chatClient =
                chatClientBuilder
                        .defaultSystem(
                                """
                                You are a board game expert.
                                Recommend board games based on the user's
                                preferences, player count, and available time.
                                """)
                        .build();
        return ChatClientAgent.builder(chatClient)
                .name("boardGameAgent")
                .description("Recommends board games")
                .enable(
                        new SessionFeature(
                                sessionService,
                                new TurnCountTrigger(20),
                                WindowCompactionStrategy.builder().lastTurns(10).build()))
                .build();
    }

    @Bean
    @Primary
    Agent<String, GameSelection> boardGameAgentV2(
            ChatClient.Builder chatClientBuilder, SessionService sessionService) {
        var chatClient =
                chatClientBuilder
                        .defaultSystem(
                                """
                                You are a board game expert.
                                Recommend board games based on the user's
                                preferences, player count, and available time.
                                """)
                        .build();
        return ChatClientAgent.builder(chatClient)
                .name("boardGameAgent")
                .description("Recommends board games")
                .enable(
                        new SessionFeature(
                                sessionService,
                                new TurnCountTrigger(20),
                                WindowCompactionStrategy.builder().lastTurns(10).build())
                )
                .outputType(GameSelection.class)
                .build();
    }

    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }
}
