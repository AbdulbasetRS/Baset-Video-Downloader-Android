package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The quality label has to read the same on screen as it is written in the strings file. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class QualityLabelTest {

    @Test
    public void everyChosenQualityHasACode() {
        assertEquals("best", Downloader.qualityCode(0));
        assertEquals("1080p", Downloader.qualityCode(1));
        assertEquals("720p", Downloader.qualityCode(2));
        assertEquals("480p", Downloader.qualityCode(3));
        assertEquals("360p", Downloader.qualityCode(4));
        assertEquals("mp3", Downloader.qualityCode(5));
    }

    @Test
    public void olderEntriesGetACodeFromTheirLabel() {
        assertEquals("best", MainActivity.codeFromLegacyLabel("MP4 · أفضل جودة"));
        assertEquals("1080p", MainActivity.codeFromLegacyLabel("MP4 · 1080p"));
        assertEquals("mp3", MainActivity.codeFromLegacyLabel("MP3 · صوت فقط"));
        assertEquals("", MainActivity.codeFromLegacyLabel(""));
        assertEquals("", MainActivity.codeFromLegacyLabel(null));
    }

    @Test
    public void labelsKeepTheirWrittenOrder() {
        String label = "\u0623\u0641\u0636\u0644 \u062C\u0648\u062F\u0629 MP4";
        String isolated = MainActivity.isolateLtr(label);
        assertEquals('\u2066', isolated.charAt(0));
        assertEquals('\u2069', isolated.charAt(isolated.length() - 1));
        assertEquals(label, isolated.substring(1, isolated.length() - 1));
    }
}
