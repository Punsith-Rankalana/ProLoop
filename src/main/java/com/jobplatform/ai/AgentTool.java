package com.jobplatform.ai;

import java.util.Map;

/**
 * Something the chat agent can do. Every tool is read-only and scoped to the signed-in user.
 * Add a new tool by writing a @Component that implements this; ToolRegistry finds it automatically.
 */
public interface AgentTool {

    /** snake_case name the model uses to call the tool. */
    String name();

    /** What the tool does and when to use it. The model decides from this text. */
    String description();

    /** Schema of the arguments (see ToolSupport.schema), or an empty map if there are none. */
    Map<String, Object> parameters();

    /** @return a JSON-friendly result: maps, lists, strings, numbers, booleans */
    Object execute(ToolContext context, Map<String, Object> args);
}
