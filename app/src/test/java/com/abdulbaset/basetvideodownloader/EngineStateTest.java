package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EngineStateTest {

    @Test
    public void currentWhenTheBinaryIsWhatWeInstalled() {
        EngineManager.State state = EngineManager.evaluate("2026.12.12", "2026.12.12", null);
        assertFalse(state.stale);
        assertTrue(state.knowsVersion());
        assertEquals("2026.12.12", state.realVersion);
    }

    @Test
    public void staleWhenTheBinaryFellBackToTheBundledOne() {
        EngineManager.State state = EngineManager.evaluate("2025.11.12", "2026.12.12", null);
        assertTrue(state.stale);
        assertTrue(state.knowsVersion());
        assertEquals("2025.11.12", state.realVersion);
    }

    @Test
    public void staleWhenNothingWasEverInstalled() {
        assertTrue(EngineManager.evaluate("2026.12.12", null, null).stale);
        assertTrue(EngineManager.evaluate("2025.11.12", "", null).stale);
    }

    @Test
    public void staleAndUnknownWhenTheProbeFails() {
        EngineManager.State state = EngineManager.evaluate(null, "2026.12.12", "HTTP 403");
        assertTrue(state.stale);
        assertFalse(state.knowsVersion());
        assertEquals("HTTP 403", state.lastError);
    }

    @Test
    public void whitespaceIsIgnored() {
        assertFalse(EngineManager.evaluate("  2026.12.12 ", "2026.12.12", null).stale);
        assertTrue(EngineManager.evaluate("   ", "2026.12.12", null).stale);
    }
}
