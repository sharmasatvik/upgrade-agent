package com.springai.upgradeagent.controller;

import com.springai.upgradeagent.plan.MigrationPlan;
import com.springai.upgradeagent.plan.MigrationPlanner;
import com.springai.upgradeagent.scan.RepoFacts;
import com.springai.upgradeagent.scan.RepoScanner;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Controller for generating a migration plan.
 */
@RestController
@RequestMapping("/api/migrations")
public class MigrationController {

    private final MigrationPlanner planner;
    private final RepoScanner scanner;

    public MigrationController(final RepoScanner scanner, final MigrationPlanner planner) {
        this.planner = planner;
        this.scanner = scanner;
    }

    /**
     * Generates a migration plan from the repository.
     *
     * @param path The path of the repository.
     *
     * @return The migration plan.
     *
     * @throws IOException if there is an error encountered.
     */
    @PostMapping("/plan")
    public PlanResponse plan(@RequestParam final String path) throws IOException {
        final var facts = scanner.scan(Path.of(path));

        return new PlanResponse(facts, planner.plan(facts));
    }

    public record PlanResponse(RepoFacts facts, MigrationPlan plan) {}
}
