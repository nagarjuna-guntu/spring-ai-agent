package com.agent.customer.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentLifecycleEvent;
import org.springframework.ai.agent.AgentListener;
import org.springframework.ai.agent.chatclient.ChatClientAgent;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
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
public class AgentConfig {

    private static final Logger log =
            LoggerFactory.getLogger(AgentConfig.class);
    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    Agent<String, ClassificationRequest> classificationAgent(ChatClient.Builder chatClientBuilder) {
        var chatClient =
                chatClientBuilder
                        .defaultSystem(
                                """
                                     You are a customer support request classifier.

                                     Classify the customer's request into one of
                                     the following categories:

                                     - BILLING: Questions about payments, invoices,
                                              charges, refunds, or subscriptions.
                                     - TECHNICAL: Questions about product functionality,
                                              errors, configuration, or troubleshooting.

                                     Include the original customer question verbatim
                                     along with its classification.

                                     Do not attempt to answer the question.
                                """)
                        .build();
        return ChatClientAgent.builder(chatClient)
                .name("classification")
                .description("Classifies the customer's queries")
                .outputType(ClassificationRequest.class)
                .build();
    }

    @Bean
    Agent<String, String> billingAgent(ChatClient.Builder chatClientBuilder) {
        var chatClient =
                chatClientBuilder
                        .defaultSystem(
                                """
                                You are a billing support assistant.
                                Write a brief, helpful response to the customer.
                                Do not promise refunds. Say that the billing team will review the account.
                                """)
                        .build();
        return ChatClientAgent.builder(chatClient)
                .name("billing")
                .description("Supports the customer's billing related queries")
                .build();
    }

    @Bean
    Agent<String, String> technicalAgent(ChatClient.Builder chatClientBuilder) {
        var chatClient =
                chatClientBuilder
                        .defaultSystem(
                                """
                                You are a technical support assistant.
                                Write a brief, helpful response to the customer.
                                Suggest one or two practical troubleshooting steps or
                                ask if they have tried turning it off and then back on again.
                                """)
                        .build();
        return ChatClientAgent.builder(chatClient)
                .name("technical")
                .description("Supports the customer's technical related queries")
                .build();
    }

    @Bean
    Agent<String, String> customerSupportAgent(
            SessionService sessionService,
            @Qualifier("classificationAgent")
                    Agent<String, ClassificationRequest> classificationAgent,
            @Qualifier("billingAgent") Agent<String, String> billingAgent,
            @Qualifier("technicalAgent") Agent<String, String> technicalAgent) {

        Node<String, ClassificationRequest> classification =
                AgentNodes.subAgent("classification", classificationAgent);
        Node<String, String> billing = AgentNodes.subAgent("billing", billingAgent);
        Node<String, String> technical = AgentNodes.subAgent("technical", technicalAgent);

        Graph<String, String> graph =
                Graph.builder()
                        .inputType(String.class)
                        .outputType(String.class)
                        .build(graphBuilder ->
                                graphBuilder
                                        .edge(graphBuilder.start, classification)
                                        .edge(
                                                classification,
                                                billing,
                                                classificationRequest ->
                                                        classificationRequest.category()
                                                                == SupportCategory.BILLING,
                                                ClassificationRequest::question)
                                        .edge(
                                                classification,
                                                technical,
                                                classificationRequest ->
                                                        classificationRequest.category()
                                                                == SupportCategory.TECHNICAL,
                                                ClassificationRequest::question)
                                        .edge(billing, graphBuilder.end)
                                        .edge(technical, graphBuilder.end));
        return GraphAgent.builder(graph)
                .name("customerSupport")
                .description("Supports the customer's queries")
                .enable(new SessionFeature(sessionService, new
                        TurnCountTrigger(20), WindowCompactionStrategy.builder()
                        .lastTurns(10)
                        .build()))
                .listener(AgentListener.of(AgentLifecycleEvent.AgentStartedEvent.class, event -> {
                    if (StringUtils.hasText(event.path())) {
                        log.info("started agent path - [{}]", event.path());
                    }
                }))
                .build();
    }
}
