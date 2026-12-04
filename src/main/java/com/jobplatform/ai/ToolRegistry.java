package com.jobplatform.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds every AgentTool bean, describes them to the model, and runs them by name. */
@Slf4j
@Component
public class ToolRegistry {

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    public ToolRegistry(List<AgentTool> all) {
        all.stream()
                .sorted(Comparator.comparing(AgentTool::name))
                .forEach(tool -> tools.put(tool.name(), tool));
    }

    public List<LlmClient.ToolSpec> specs() {
        List<LlmClient.ToolSpec> specs = new ArrayList<>();
        for (AgentTool tool : tools.values()) {
            specs.add(new LlmClient.ToolSpec(tool.name(), tool.description(), tool.parameters()));
        }
        return specs;
    }

    /** Never throws: a failing or unknown tool becomes an error result the model can explain to the user. */
    public Object execute(String name, ToolContext context, Map<String, Object> args) {
        AgentTool tool = tools.get(name);
        if (tool == null) {
            return Map.of("error", "Unknown tool.");
        }
        try {
            return tool.execute(context, args == null ? Map.of() : args);
        } catch (RuntimeException e) {
            log.warn("Tool {} failed: {}", name, e.getMessage());
            return Map.of("error", "The lookup failed. Tell the user you could not check that right now.");
        }
    }
}
