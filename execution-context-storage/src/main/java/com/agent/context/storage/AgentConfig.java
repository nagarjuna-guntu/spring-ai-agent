package com.agent.context.storage;

import lombok.extern.slf4j.Slf4j;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentLifecycleEvent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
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
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
@Slf4j
public class AgentConfig {

    private static final SerializableStorage.Key<String> QUESTION =
            SerializableStorage.Key.of("question", String.class);

    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    Agent<String, Classification> classificationAgent(ChatClient.Builder chatClientBuilder) {
        var chatclient =
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                Classify the customer's support question
                                into exactly one of the following categories:

                                - BILLING: Charges, payments, invoices, and refunds.
                                - TECHNICAL: Product usage, errors, and troubleshooting.
                                """)
                        .build();
        return ChatClientAgent.of(chatclient, Classification.class);
    }

    @Bean
    Agent<String, String> billingAgent(ChatClient.Builder chatClientBuilder) {
        var chatclient =
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                You are a customer support agent specializing
                                in billing issues. Help the customer resolve
                                their billing question.
                                """)
                        .build();
        return ChatClientAgent.of(chatclient, String.class);
    }

    @Bean
    Agent<String, String> technicalAgent(ChatClient.Builder chatClientBuilder) {
        return ChatClientAgent.of(
                chatClientBuilder
                        .clone()
                        .defaultSystem(
                                """
                                You are a technical support assistant.
                                Write a brief, helpful response to the customer.
                                Suggest one or two practical troubleshooting steps or
                                ask if they have tried turning it off and then back on again.
                                """)
                        .build());
    }

    @Bean
    Agent<String, String> customerSupportAgent(
            SessionService sessionService,
            @Qualifier("classificationAgent") Agent<String, Classification> classificationAgent,
            @Qualifier("billingAgent") Agent<String, String> billingAgent,
            @Qualifier("technicalAgent") Agent<String, String> technicalAgent) {
        Node<String, Classification> classification =
                AgentNodes.subAgent("classification", classificationAgent);
        Node<String, String> billing = AgentNodes.subAgent("billing", billingAgent);
        Node<String, String> technical = AgentNodes.subAgent("technical", technicalAgent);
        Node<String, String> captureQuestion =
                AgentNodes.builder("captureQuestion")
                        .inputType(String.class)
                        .outputType(String.class)
                        .action((question, context) -> {
                            context.getStorage().set(QUESTION, question);
                            return question;
                        })
                        .build();

        Node<Classification, String> billingQuestion = restoreQuestion("billingQuestion");
        Node<Classification, String> technicalQuestion = restoreQuestion("technicalQuestion");

        Graph<String, String> graph =
                Graph.builder()
                        .inputType(String.class)
                        .outputType(String.class)
                        .build(graphBuilder ->
                                graphBuilder
                                        .edge(graphBuilder.start, captureQuestion)
                                        .edge(captureQuestion, classification)
                                        .conditionalEdge(
                                                classification,
                                                billingQuestion,
                                                result ->
                                                        result.category()
                                                                == SupportCategory.BILLING)
                                        .conditionalEdge(
                                                classification,
                                                technicalQuestion,
                                                result ->
                                                        result.category()
                                                                == SupportCategory.TECHNICAL)
                                        .edge(billingQuestion, billing)
                                        .edge(technicalQuestion, technical)
                                        .edge(billing, graphBuilder.end)
                                        .edge(technical, graphBuilder.end));
        return GraphAgent.builder(graph)
                .name("customerSupport")
                .description("Supports the customer's queries")
                .enable(
                        new SessionFeature(
                                sessionService,
                                new TurnCountTrigger(20),
                                WindowCompactionStrategy.builder().lastTurns(10).build()))
                .listener(
                        AgentListener.of(
                                AgentLifecycleEvent.AgentStartedEvent.class,
                                event -> {
                                    if (StringUtils.hasText(event.path())) {
                                        log.info("started agent path - [{}]", event.path());
                                    }
                                }))
                .build();
    }

    private Node<Classification, String> restoreQuestion(String name) {
        return AgentNodes.builder(name)
                .inputType(Classification.class)
                .outputType(String.class)
                .action((_, context) -> context.getStorage().get(QUESTION))
                .build();
    }
}
