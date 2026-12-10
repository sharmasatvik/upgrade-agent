package com.springai.upgradeagent.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.web.bind.annotation.*;

/**
 * Controller to maintain memory of earlier chats and contexts.
 */
@RestController
@RequestMapping("/api/conversation")
public class MigrationChatController {

    private final ChatClient chatClient;

    public MigrationChatController(final ChatClient chatClient
            , final SessionService sessionService) {
        this.chatClient = chatClient.mutate()
                                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                                    .build();
    }

    /**
     * The chat to refer to during the current conversation.
     *
     * @param conversationId The conversation id of the earlier chat.
     * @param message        The current message context.
     *
     * @return The response received from the AI agent.
     */
    @PostMapping("/{conversationId}")
    public String chat(@PathVariable final String conversationId
            , @RequestBody final String message) {
        return chatClient.prompt()
                         .user(message)
                         .advisors(SessionAdvisors.session(conversationId))
                         .call()
                         .content();
    }
}
