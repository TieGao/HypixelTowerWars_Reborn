package io.github.pako25.towerWars.application.match;

import io.github.pako25.towerWars.domain.match.JoinSource;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MatchPermissionsTest {

    @Test
    void allDeclaredPermissionsAreUniqueAndNonBlank() {
        assertEquals(10, MatchPermissions.ALL.size());
        assertEquals(MatchPermissions.ALL.size(), new HashSet<>(MatchPermissions.ALL).size());
        assertTrue(MatchPermissions.ALL.stream().allMatch(p -> p.startsWith("towerwars.")));
    }

    @Test
    void revokingPlayBlocksEveryPlayerJoinSource() {
        Set<String> withoutPlay = new HashSet<>(MatchPermissions.ALL);
        withoutPlay.remove(MatchPermissions.PLAY);
        for (JoinSource source : JoinSource.values()) {
            if (source == JoinSource.INTERNAL) continue;
            assertFalse(MatchPermissions.allows(source, withoutPlay::contains),
                    source + " must require towerwars.play");
        }
    }

    @Test
    void signRequiresBothBasePlayAndUseSign() {
        Set<String> all = new HashSet<>(MatchPermissions.ALL);
        assertTrue(MatchPermissions.allows(JoinSource.SIGN, all::contains));
        all.remove(MatchPermissions.USE_SIGN);
        assertFalse(MatchPermissions.allows(JoinSource.SIGN, all::contains));
        assertTrue(MatchPermissions.allows(JoinSource.COMMAND, all::contains));
        assertTrue(MatchPermissions.allows(JoinSource.PARTY, all::contains));
    }

    @Test
    void internalSourceBypassesPermissionGate() {
        assertTrue(MatchPermissions.allows(JoinSource.INTERNAL, perm -> false));
        assertEquals(List.of(), MatchPermissions.requiredFor(JoinSource.INTERNAL));
    }

    @Test
    void forceStartRequiresItsOwnPermission() {
        assertTrue(MatchPermissions.canForceStart(MatchPermissions.FORCE_START::equals));
        assertFalse(MatchPermissions.canForceStart(MatchPermissions.PLAY::equals));
    }
}
