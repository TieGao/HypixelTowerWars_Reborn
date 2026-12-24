package io.github.pako25.towerWars.application.match;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReconnectGraceServiceTest {

    private static final class FakeScheduler implements ReconnectGraceService.Scheduler {
        private long nowTick;
        private final List<Scheduled> scheduled = new ArrayList<>();

        private static final class Scheduled implements ReconnectGraceService.Handle {
            private final long dueTick;
            private final Runnable task;
            private boolean cancelled;

            private Scheduled(long dueTick, Runnable task) {
                this.dueTick = dueTick;
                this.task = task;
            }

            @Override
            public void cancel() {
                cancelled = true;
            }
        }

        @Override
        public ReconnectGraceService.Handle schedule(long delayTicks, Runnable task) {
            Scheduled entry = new Scheduled(nowTick + delayTicks, task);
            scheduled.add(entry);
            return entry;
        }

        void advanceTo(long tick) {
            nowTick = tick;
            for (Scheduled entry : new ArrayList<>(scheduled)) {
                if (!entry.cancelled && entry.dueTick <= nowTick) {
                    entry.task.run();
                }
            }
        }

        long activeTasks() {
            return scheduled.stream().filter(e -> !e.cancelled).count();
        }
    }

    private static final class Fixture {
        final FakeScheduler scheduler = new FakeScheduler();
        final ReconnectGraceService service = new ReconnectGraceService(() -> scheduler.nowTick, scheduler);
        final ReconnectGraceService.LaneKey lane = new ReconnectGraceService.LaneKey(
                UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    void disabledGraceDoesNotScheduleOrHoldPlayers() {
        Fixture f = new Fixture();
        assertFalse(f.service.begin(UUID.randomUUID(), f.lane, 0, () -> {}));
        assertFalse(f.service.begin(UUID.randomUUID(), f.lane, -5, () -> {}));
        assertEquals(0, f.service.activePlayerCount());
        assertEquals(0, f.scheduler.activeTasks());
    }

    @Test
    void staggeredTeamDisconnectsExpireTogetherAtTheEarliestDeadline() {
        Fixture f = new Fixture();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        List<UUID> expired = new ArrayList<>();

        assertTrue(f.service.begin(first, f.lane, 300, () -> expired.add(first)));
        assertEquals(6_000L, f.service.expiresAtTick(first));
        assertEquals(1, f.scheduler.activeTasks());

        // Second teammate disconnects 200 ticks (10s) later.
        f.scheduler.advanceTo(200L);
        assertTrue(f.service.begin(second, f.lane, 300, () -> expired.add(second)));
        assertEquals(6_000L, f.service.expiresAtTick(second));
        assertEquals(1, f.scheduler.activeTasks(), "one shared lane task, not one per player");

        // Neither is expired one tick before the shared deadline.
        f.scheduler.advanceTo(5_999L);
        assertTrue(expired.isEmpty());

        // At the shared deadline both expire in the same tick.
        f.scheduler.advanceTo(6_000L);
        assertEquals(2, expired.size());
        assertTrue(expired.containsAll(List.of(first, second)));
        assertEquals(0, f.service.activePlayerCount());
        assertEquals(0, f.service.activeLaneCount());
        assertEquals(0, f.scheduler.activeTasks());
    }

    @Test
    void restoringOneMemberDoesNotCancelTheLaneWhileOthersRemainOffline() {
        Fixture f = new Fixture();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        List<UUID> expired = new ArrayList<>();
        assertTrue(f.service.begin(first, f.lane, 300, () -> expired.add(first)));
        f.scheduler.advanceTo(100L);
        assertTrue(f.service.begin(second, f.lane, 300, () -> expired.add(second)));

        assertTrue(f.service.restore(first));
        assertFalse(f.service.isReconnecting(first));
        assertTrue(f.service.isReconnecting(second));
        assertEquals(1, f.scheduler.activeTasks());
        assertEquals(6_000L, f.service.expiresAtTick(second));
        assertEquals(295, f.service.remainingSeconds(second), "shared deadline is 5900 ticks away");

        f.scheduler.advanceTo(6_000L);
        assertEquals(List.of(second), expired);
    }

    @Test
    void restoringLastMemberCancelsTheSharedLaneTask() {
        Fixture f = new Fixture();
        UUID player = UUID.randomUUID();
        assertTrue(f.service.begin(player, f.lane, 300, () -> fail("must not expire")));
        assertTrue(f.service.restore(player));
        assertFalse(f.service.restore(player));
        assertEquals(0, f.service.activeLaneCount());
        assertEquals(0, f.scheduler.activeTasks());
        f.scheduler.advanceTo(10_000L);
    }

    @Test
    void expireDueFallbackUsesTheSameSingleTickClock() {
        Fixture f = new Fixture();
        UUID player = UUID.randomUUID();
        List<UUID> expired = new ArrayList<>();
        assertTrue(f.service.begin(player, f.lane, 10, () -> expired.add(player)));
        f.scheduler.nowTick = 199L;
        f.service.expireDue();
        assertTrue(expired.isEmpty());
        f.scheduler.nowTick = 200L;
        f.service.expireDue();
        assertEquals(List.of(player), expired);
        assertEquals(0, f.service.activePlayerCount());
    }

    @Test
    void clearCancelsEveryTaskAndCallback() {
        Fixture f = new Fixture();
        UUID player = UUID.randomUUID();
        assertTrue(f.service.begin(player, f.lane, 300, () -> fail("must not expire")));
        f.service.clear();
        assertEquals(0, f.service.activePlayerCount());
        assertEquals(0, f.service.activeLaneCount());
        assertEquals(0, f.scheduler.activeTasks());
        f.scheduler.advanceTo(10_000L);
    }
}
