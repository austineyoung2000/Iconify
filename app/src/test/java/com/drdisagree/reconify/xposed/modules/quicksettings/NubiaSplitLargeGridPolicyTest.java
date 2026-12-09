package com.drdisagree.reconify.xposed.modules.quicksettings;

import static org.junit.Assert.*;
import org.junit.Test;

public class NubiaSplitLargeGridPolicyTest {
    @Test public void boundsAndCounts() {
        assertTrue(NubiaSplitLargeGridPolicy.valid(1, 4, 60));
        assertTrue(NubiaSplitLargeGridPolicy.valid(4, 4, 100));
        assertFalse(NubiaSplitLargeGridPolicy.valid(5, 4, 100));
        assertFalse(NubiaSplitLargeGridPolicy.valid(4, 0, 100));
        assertEquals(16, NubiaSplitLargeGridPolicy.count(4, 4));
        assertEquals(4, NubiaSplitLargeGridPolicy.count(1, 4));
    }
    @Test public void scaledTilesStayCenteredAndFollowDirection() {
        assertEquals(60, NubiaSplitLargeGridPolicy.scaled(100, 60));
        assertEquals(30, NubiaSplitLargeGridPolicy.left(0, 4, 10, 100, 60, false));
        assertEquals(330, NubiaSplitLargeGridPolicy.left(0, 4, 10, 100, 60, true));
        assertEquals(30, NubiaSplitLargeGridPolicy.left(4, 4, 10, 100, 60, false));
    }
}
