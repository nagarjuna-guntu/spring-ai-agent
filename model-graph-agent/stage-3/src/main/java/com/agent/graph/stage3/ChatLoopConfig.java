package com.agent.graph.stage3;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatLoopConfig {

    @Bean
    ApplicationRunner ask(@Qualifier("gameRecommendationAgent") Agent<String, String> agent) {
        return _ -> {
            IO.println("How can I help? (type 'exit' to quit)\\n");
            while (true) {
                var input = IO.readln("> ");
                if (input == null || "exit".equalsIgnoreCase(input.trim())) break;
                if (input.isBlank()) continue;
                var agentResult = agent.result(input, RunIdentification.forSession("DEMO"));
                var answer = agentResult.output();
                IO.println("\n - " + answer + "\n");
            }
        };
    }

}
