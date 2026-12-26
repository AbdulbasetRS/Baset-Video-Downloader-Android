package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class EngineVersionParseTest {

    @Test
    public void readsTheBundledVersion() {
        assertEquals("2025.11.12", EngineManager.pickVersion("2025.11.12\n"));
    }

    @Test
    public void readsTheUpdatedVersion() {
        assertEquals("2026.12.12", EngineManager.pickVersion("2026.12.12\n"));
    }

    @Test
    public void ignoresLinesAroundIt() {
        assertEquals("2026.12.12", EngineManager.pickVersion("WARNING: something\n2026.12.12\n"));
    }

    @Test
    public void returnsNullWhenNothingLooksLikeAVersion() {
        assertNull(EngineManager.pickVersion(null));
        assertNull(EngineManager.pickVersion(""));
        assertNull(EngineManager.pickVersion("ERROR: nope\n"));
    }
}
