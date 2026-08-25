package com.mikrotikmcp.router;

import com.mikrotikmcp.credentials.CredentialRecord;

public interface RouterTransport {
    RouterExecutionResult execute(CredentialRecord profile, CompiledRouterCommand command) throws Exception;
}
