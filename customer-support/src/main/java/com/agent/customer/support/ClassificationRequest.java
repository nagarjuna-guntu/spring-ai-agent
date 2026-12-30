package com.agent.customer.support;

public record ClassificationRequest(
        String question,
        SupportCategory category

) {}
