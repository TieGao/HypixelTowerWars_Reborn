package io.github.pako25.towerWars.domain.match;

import java.util.UUID;

/** Join result plus the offending member UUID for batch failures. */
public record JoinOutcome(JoinResult result, UUID failedMember) {

    public static final JoinOutcome SUCCESS = new JoinOutcome(JoinResult.SUCCESS, null);

    public JoinOutcome {
        if (result == null) throw new IllegalArgumentException("result must not be null");
    }

    public static JoinOutcome failure(JoinResult result) {
        return new JoinOutcome(result, null);
    }

    public static JoinOutcome memberFailure(JoinResult result, UUID member) {
        return new JoinOutcome(result, member);
    }

    public boolean isSuccess() {
        return result == JoinResult.SUCCESS;
    }
}
