package com.springai.upgradeagent.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import static org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE;

/**
 * Controller for streaming the text received from the agent directly for
 * large answers.
 */
@RestController
@RequestMapping("/api/chat")
public class StreamController {

    private final ChatClient chatClient;

    public StreamController(final ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Streams chunks of messages received from the agent for large answers.
     *
     * @param message The message to stream.
     *
     * @return The message.
     */
    @GetMapping(value = "/stream", produces = TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam final String message) {
        return chatClient.prompt()
                         .user(message)
                         .stream()
                         .content();
    }
}
