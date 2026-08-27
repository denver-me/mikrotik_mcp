package com.mikrotikmcp.router.transport;

import com.mikrotikmcp.credentials.CredentialRecord;
import com.mikrotikmcp.router.model.CompiledRouterCommand;

public interface RouterTransport {
    TransportExecutionResult execute(CredentialRecord profile, CompiledRouterCommand command) throws Exception;
}
