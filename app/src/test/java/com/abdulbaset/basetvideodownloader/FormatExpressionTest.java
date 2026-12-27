package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FormatExpressionTest {

    @Test
    public void prefersH264AndAacFirst() {
        String best = Downloader.videoFormat(0);
        assertTrue(best.startsWith("bv*[vcodec^=avc1]+ba[acodec^=mp4a]"));
        assertTrue("the plain fallback must stay", best.endsWith("/b"));
        assertTrue(best.contains("/b[vcodec^=avc1]"));
    }

    @Test
    public void keepsTheHeightCaps() {
        assertEquals("bv*[vcodec^=avc1][height<=720]+ba[acodec^=mp4a]/b[vcodec^=avc1][height<=720]/bv*[height<=720]+ba/b[height<=720]/b",
                Downloader.videoFormat(2));
    }

    @Test
    public void readsFfmpegsRealErrorNotItsProgress() {
        String output = "frame=  120\nfps=30\nout_time_us=4000000\nUnknown encoder 'libx264'\n";
        assertEquals("Unknown encoder 'libx264'", Downloader.lastLines(output, 3));
    }

    @Test
    public void skipsBlankLinesWhenLookingForTheError() {
        assertEquals("Conversion failed!", Downloader.lastLines("a=1\nb=2\n\nConversion failed!\n", 3));
    }
}
