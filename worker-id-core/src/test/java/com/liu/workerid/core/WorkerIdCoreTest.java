package com.liu.workerid.core;

import com.liu.workerid.support.AbstractWorkerIdAllocator;
import com.liu.workerid.support.LocalWorkerIdAllocator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerIdCoreTest {

    @AfterEach
    void resetFacade() {
        // WorkerId is a process-wide static facade; clear it between tests.
        WorkerId.unbind();
    }

    // ---- LocalWorkerIdAllocator -------------------------------------------------

    @Test
    void localAllocatorReturnsFixedIdAndIsStable() {
        LocalWorkerIdAllocator allocator = new LocalWorkerIdAllocator(5, 10);
        assertEquals(5L, allocator.allocate());
        assertEquals(-1L, allocator.renew());
        assertTrue(allocator.isStable());
    }

    @Test
    void localAllocatorRejectsOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> new LocalWorkerIdAllocator(2000, 10));
        assertThrows(IllegalArgumentException.class, () -> new LocalWorkerIdAllocator(-1, 10));
    }

    // ---- AbstractWorkerIdAllocator.firstFree ----------------------------------

    @Test
    void firstFreeFindsLowestFreeSlot() {
        AbstractWorkerIdAllocator alloc = new LocalWorkerIdAllocator(0, 10); // maxWorkerId = 1023
        assertEquals(0, alloc.firstFree(new long[]{}));
        assertEquals(2, alloc.firstFree(new long[]{0, 1, 3}));
        assertEquals(1, alloc.firstFree(new long[]{0, 2, 3}));
    }

    @Test
    void firstFreeReturnsMinusOneWhenFull() {
        AbstractWorkerIdAllocator alloc = new LocalWorkerIdAllocator(0, 3); // id space 0..7
        long[] all = {0, 1, 2, 3, 4, 5, 6, 7};
        assertEquals(-1, alloc.firstFree(all));
    }

    // ---- WorkerId facade + WorkerIdHolder -------------------------------------

    @Test
    void facadeThrowsBeforeAllocation() {
        assertFalse(WorkerId.allocated());
        assertThrows(IllegalStateException.class, WorkerId::current);
    }

    @Test
    void holderBindsFacadeAndNotifiesListenersAndCloses() {
        WorkerIdHolder holder = new WorkerIdHolder("inst-1");
        holder.setWorkerId(7);

        assertEquals(7, WorkerId.current());
        assertEquals("inst-1", WorkerId.instanceId());
        assertTrue(WorkerId.allocated());

        boolean[] fired = {false};
        holder.addListener(e -> {
            fired[0] = true;
            assertEquals(7, e.getOldWorkerId());
            assertEquals(9, e.getNewWorkerId());
            assertEquals("inst-1", e.getInstanceId());
        });
        holder.setWorkerId(9); // change -> listeners notified
        assertTrue(fired[0]);
        assertEquals(9, WorkerId.current());

        holder.close();
        assertFalse(WorkerId.allocated());
        assertThrows(IllegalStateException.class, WorkerId::current);
    }

    @Test
    void holderOnlyNotifiesOnActualChange() {
        WorkerIdHolder holder = new WorkerIdHolder("inst-2");
        holder.setWorkerId(3);
        int[] count = {0};
        holder.addListener(e -> count[0]++);
        // setting the same value must not fire
        holder.setWorkerId(3);
        assertEquals(0, count[0]);
        holder.setWorkerId(4);
        assertEquals(1, count[0]);
    }
}
