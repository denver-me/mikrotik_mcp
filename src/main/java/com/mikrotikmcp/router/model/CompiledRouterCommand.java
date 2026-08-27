package com.mikrotikmcp.router.model;

import java.util.List;
import java.util.Map;

/** The protocol-specific request produced by the normalized command compiler. */
public sealed interface CompiledRouterCommand
        permits CompiledRouterCommand.Ssh, CompiledRouterCommand.Api, CompiledRouterCommand.Rest {

    record Ssh(String command) implements CompiledRouterCommand {
    }

    /** API words are kept structured; the API transport will encode word lengths. */
    record Api(String command, Map<String, Object> attributes, List<String> queries)
            implements CompiledRouterCommand {
        public Api {
            attributes = Map.copyOf(attributes);
            queries = List.copyOf(queries);
        }
    }

    record Rest(String method, String path, Map<String, Object> query, Map<String, Object> body)
            implements CompiledRouterCommand {
        public Rest {
            query = Map.copyOf(query);
            body = Map.copyOf(body);
        }
    }
}
