package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FormatExpressionTest {

    @Test
    public void instagramPrefersH264AndAac() {
        String best = Downloader.videoFormat(0, true);
        assertTrue(best.startsWith("bv*[vcodec^=avc1]+ba[acodec^=mp4a]"));
        assertTrue(best.contains("/b[vcodec^=avc1]"));
    }

    @Test
    public void everyOtherSiteTakesTheBestStreamWhateverTheCodec() {
        String best = Downloader.videoFormat(0, false);
        assertEquals("bv*+ba/b/b", best);
        assertTrue("no codec preference outside Instagram", !best.contains("avc1"));
    }

    @Test
    public void theChosenQualityStillCapsTheOtherSites() {
        assertEquals("bv*[height<=720]+ba/b[height<=720]/b", Downloader.videoFormat(2, false));
        assertEquals("bv*[height<=1080]+ba/b[height<=1080]/b", Downloader.videoFormat(1, false));
    }

    @Test
    public void instagramKeepsTheCapsToo() {
        assertEquals("bv*[vcodec^=avc1][height<=720]+ba[acodec^=mp4a]/b[vcodec^=avc1][height<=720]/bv*[height<=720]+ba/b[height<=720]/b",
                Downloader.videoFormat(2, true));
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
