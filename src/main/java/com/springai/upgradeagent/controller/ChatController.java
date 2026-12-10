package com.springai.upgradeagent.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes API requests to the AI agent.
 */
@RestController
public class ChatController {

    private final ChatClient chatClient;

    public ChatController(final ChatClient chatClient) {
        this.chatClient = chatClient.mutate().build();
    }

    /**
     * Sends a request to chat with the AI agent.
     *
     * @param message The message for the agent to consume.
     *
     * @return The response received from the agent.
     */
    @GetMapping("/api/chat")
    public String chat(@RequestParam String message) {
        return chatClient.prompt()
                         .user(message)
                         .call()
                         .content();
    }
}
