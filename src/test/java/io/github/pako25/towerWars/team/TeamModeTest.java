package io.github.pako25.towerWars.team;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests TeamMode parsing/fallback behaviour used by commands and settings.
 *
 * Pure Java, no Bukkit type is touched.
 */
class TeamModeTest {

    // ---------------------------------------------------------------- key

    @Test
    void keysAreLowercaseIdentifiers() {
        assertEquals("solo", TeamMode.SOLO.key());
        assertEquals("team", TeamMode.TEAM.key());
    }

    // ---------------------------------------------------------------- parse

    @Test
    void parseAcceptsExactLowercaseNames() {
        assertEquals(TeamMode.SOLO, TeamMode.parse("solo"));
        assertEquals(TeamMode.TEAM, TeamMode.parse("team"));
    }

    @Test
    void parseIsCaseInsensitiveAndTrimsWhitespace() {
        assertEquals(TeamMode.TEAM, TeamMode.parse("TEAM"));
        assertEquals(TeamMode.TEAM, TeamMode.parse("  Team  "));
        assertEquals(TeamMode.SOLO, TeamMode.parse("SoLo"));
        assertEquals(TeamMode.TEAM, TeamMode.parse("\tteam\n"));
    }

    @Test
    void parseReturnsNullForUnknownOrBlankInput() {
        assertNull(TeamMode.parse(null));
        assertNull(TeamMode.parse(""));
        assertNull(TeamMode.parse("   "));
        assertNull(TeamMode.parse("teams"));
        assertNull(TeamMode.parse("duo"));
        assertNull(TeamMode.parse("solo1"));
    }

    // ---------------------------------------------------------------- fromConfig

    @Test
    void fromConfigReadsValidModes() {
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig("solo"));
        assertEquals(TeamMode.TEAM, TeamMode.fromConfig("TEAM"));
        assertEquals(TeamMode.TEAM, TeamMode.fromConfig(" team "));
    }

    @Test
    void fromConfigFallsBackToSoloForBlankUnknownOrNull() {
        // blank/missing/unknown config must keep the pre-team-mode solo behaviour
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig(null));
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig(""));
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig("   "));
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig("bogus"));
        assertEquals(TeamMode.SOLO, TeamMode.fromConfig("2"));
    }
}
