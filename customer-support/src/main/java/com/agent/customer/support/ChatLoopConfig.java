package com.agent.customer.support;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatLoopConfig {

    @Bean
    ApplicationRunner ask(@Qualifier("customerSupportAgent") Agent<String, String> agent) {
        return args -> {
            IO.println("How can I help? (type 'exit' to quit)\\n");
            while (true) {
                var input = IO.readln("> ");
                if (input == null || "exit".equalsIgnoreCase(input.trim())) break;
                if (input.isBlank()) continue;
                var answer = agent.result(input, RunIdentification.forSession("DEMO"))
                        .output();
                IO.println("\n - " + answer + "\n");
            }
        };
    }

}
