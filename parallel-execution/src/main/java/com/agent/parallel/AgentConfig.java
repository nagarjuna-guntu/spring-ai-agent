package com.agent.parallel;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.serialization.SerializableStorage;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.List;

@Configuration
public class AgentConfig {
    private static final SerializableStorage.Key<String> REQUEST = SerializableStorage.Key.of("request", String.class);

    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    Node<String, String> captureRequestNode() {
        return AgentNodes.builder("captureRequest")
                .inputType(String.class)
                .outputType(String.class)
                .action((input, ctx) -> {
                    ctx.getRoot().getStorage().set(REQUEST, input);
                    return input;
                })
                .build();
    }

    @Bean
    Node<String, String> enrichRecommendationsNode() {
        return AgentNodes.builder("enrichRecommendations")
                .inputType(String.class)
                .outputType(String.class)
                .action((input, ctx) -> {
                    var request = ctx.getRoot().getStorage().get(REQUEST);

                    return """
            ORIGINAL REQUEST:

            %s

            GAME RECOMMENDATIONS:

            %s
            """.formatted(request, input);
                })
                .build();
    }

    @Bean
    Agent<String, String> warmupAgent(ChatClient.Builder chatClientBuilder, BoardGameTools boardGameTools) {
        var chatClient =
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                You are a board game enthusiast working
                                at a board game cafe.
                                Recommend two or three short, accessible
                                board games to kick off a game night.
                                Consider the number of players, their
                                experience levels, preferences, and                                   \s
                                Only recommend games from our catalog.
                                Include the estimated playing time and
                                explain why each game is a good fit.                                                                                                                                                                                                       \
                                """)
                        .defaultTools(boardGameTools)
                        .build();
        return ChatClientAgent.of(chatClient, String.class);
    }

    @Bean
    Agent<String, String> mainEventAgent(ChatClient.Builder chatClientBuilder, BoardGameTools boardGameTools) {
        var chatClient =
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                You are a board game enthusiast working
                                                                     at a board game cafe.

                                                                     Recommend two or three substantial board
                                                                     games that could serve as the centerpiece
                                                                     of a game night.

                                                                     Consider the number of players, their
                                                                     experience levels, preferences, and
                                                                     available time.

                                                                     Only recommend games from our catalog.
                                                                     Include the estimated playing time and
                                                                     explain why each game is a good fit.                                                                                                                                                                                                      \
                                """)
                        .defaultTools(boardGameTools)
                        .build();
        return ChatClientAgent.of(chatClient, String.class);
    }

    @Bean
    Agent<String, String> closerAgent(ChatClient.Builder chatClientBuilder, BoardGameTools boardGameTools) {
        var chatClient =
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                You are a board game enthusiast working
                                                                            at a board game cafe.

                                                                            Recommend two or three light, entertaining
                                                                            board games to conclude a game night.
                                                                            Favor games that are easy to learn and
                                                                            enjoyable even when players are tired.

                                                                            Consider the number of players, their
                                                                            experience levels, preferences, and
                                                                            available time.

                                                                            Only recommend games from our catalog.
                                                                            Include the estimated playing time and
                                                                            explain why each game is a good fit.                                                                                                                                                                                                       \
                                """)
                        .defaultTools(boardGameTools)
                        .build();
        return ChatClientAgent.of(chatClient, String.class);
    }

    @Bean
    Agent<String, String> plannerAgent(ChatClient.Builder chatClientBuilder) {
        var chatClient = chatClientBuilder.clone()
                .defaultSystem("""
        You are responsible for planning an enjoyable
        board game night.

        You will receive candidate games for a warm-up,
        a main event, and a closing game.

        Select one game for each portion of the evening,
        taking into consideration the original request,
        player preferences, and available time.

        Ensure that the total playing time, including
        time for setup and teaching the rules, fits
        within the available time.

        Do not recommend the same game twice.
        Present a schedule for the evening and explain
        why you selected each game.
        """)
                .build();

        return ChatClientAgent.of(chatClient, String.class);
    }



    @Bean
    @Primary
    Agent<String, String> gameGrapherAgent(
            Agent<String, String> warmupAgent,
            Agent<String, String> mainEventAgent,
            Agent<String, String> closerAgent,
            Agent<String, String> plannerAgent,
            Node<String, String> captureRequestNode,
            Node<String, String> enrichRecommendationsNode,
            SessionService sessionService
    ) {
        Node<String, String> recommend = AgentNodes.parallel(
                "recommend",
                List.of(AgentNodes.subAgent("warmup", warmupAgent),
                        AgentNodes.subAgent("main", mainEventAgent),
                        AgentNodes.subAgent("closer", closerAgent)),
                SelectionPolicy.all(),
                results -> String.join("\n\n", results),
                String.class
                );

        Node<String, String> planner = AgentNodes.subAgent("planner", plannerAgent);
        var graph = Graph.sequence(captureRequestNode).then(recommend).then(enrichRecommendationsNode).then(planner).build();

        return GraphAgent.builder(graph)
                .enable(
                        new SessionFeature(
                                sessionService,
                                new TurnCountTrigger(20),
                                WindowCompactionStrategy.builder().lastTurns(10).build()))
                .listener(
                        AgentListener.of(
                                NodeEvent.class,
                                nodeEvent -> {
                                    if (nodeEvent instanceof NodeEvent.NodeStartedEvent event) {
                                        IO.println(" ~~~ " + event.node());
                                    }
                                }))
                .build();
    }
}
