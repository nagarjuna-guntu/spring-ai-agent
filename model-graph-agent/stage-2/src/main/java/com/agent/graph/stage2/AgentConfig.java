package com.agent.graph.stage2;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.graph.ModelGraphAgent;
import org.springframework.ai.agent.graph.NodeEvent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.session.SessionFeature;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

@Configuration
public class AgentConfig {

    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    Agent<String, String> gameRecommendationAgent(
            ChatModel chatModel, SessionService sessionService) {
        Node<String, String> recommend =
                AgentNodes.builder("recommend")
                        .inputType(String.class)
                        .outputType(String.class)
                        .actionWithModel(
                                (input, context) -> Objects.requireNonNullElse(
                                        context.call(new UserMessage(input)).getText(),
                                                "No recommendation generated."))
                        .build();

        Node<String, String> critique = AgentNodes.builder("critique")
                .inputType(String.class)
                .outputType(String.class)
                .actionWithModel((_, context) -> Objects.requireNonNullElse(
                    context.call(new UserMessage("""
                                        Critically evaluate your recommendation
                                        against the user's original requirements.
                                        Identify any shortcomings, inaccuracies,
                                        or potential mismatches.
                                        """)).getText(), "No Critique generated."))
                .build();

        Node<String, String> refine =
                AgentNodes.builder("refine")
                        .inputType(String.class)
                        .outputType(String.class)
                        .actionWithModel((_, context) ->
                                Objects.requireNonNullElse(
                                        context.call(
                                                        new UserMessage(
                                                                """
                                                                Taking your critique into consideration,
                                                                provide a final recommendation. If necessary,
                                                                recommend a different game that better fits
                                                                the user's requirements.
                                                                """))
                                                .getText(),
                                        "No refinement generated."))
                        .build();

        Graph<String, String> graph = Graph.sequence(recommend)
                .then(critique)
                .then(refine)
                .build();
        return ModelGraphAgent.builder(graph, chatModel)
                .instructions(
                        """
                        You are a knowledgeable board game enthusiast.
                        Recommend board games based on the user's
                        preferences and explain why they are a good fit.
                        """)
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
                                        IO.println(
                                                AnsiOutput.toString(
                                                        AnsiColor.BRIGHT_BLACK,
                                                        AnsiStyle.ITALIC,
                                                        "  → " + event.node(),
                                                        AnsiStyle.NORMAL));
                                    }
                                }))
                .build();
    }
}
