package com.springai.upgradeagent.controller;

import com.springai.upgradeagent.tools.ProjectFileTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

/**
 * Controller for accessing a localized project.
 */
@RequestMapping("/api/project")
@RestController
public class ProjectController {

    private final ChatClient chatClient;

    public ProjectController(final ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Asks the agent questions related to the project which needs to be migrated.
     *
     * @param path     The path of the project.
     * @param question The question which the user wants to ask.
     *
     * @return The answer received from the AI agent.
     */
    @GetMapping("/ask")
    public String ask(@RequestParam final String path, @RequestParam final String question) {
        return chatClient.prompt()
                         .user(question)
                         .tools(new ProjectFileTools(Path.of(path)))
                         .call()
                         .content();
    }
}
