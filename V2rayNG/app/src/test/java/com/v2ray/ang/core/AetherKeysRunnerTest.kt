package com.v2ray.ang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AetherKeysRunnerTest {
    @Test
    fun commandParserHandlesEmptyInputAndKnownPrefixes() {
        assertEquals(emptyList<String>(), AetherKeysRunner.parseCommand(""))
        assertEquals(listOf("--register", "wg"), AetherKeysRunner.parseCommand("aether --register wg"))
        assertEquals(listOf("--register", "wg"), AetherKeysRunner.parseCommand("axng-tunnel --register wg"))
    }

    @Test
    fun commandParserKeepsQuotedArgumentsTogether() {
        assertEquals(
            listOf("--api-host", "Example Host"),
            AetherKeysRunner.parseCommand("axng-tunnel --api-host \"Example Host\""),
        )
    }
}
