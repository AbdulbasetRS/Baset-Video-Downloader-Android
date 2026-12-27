package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class YouTubeBlockTest {

    /** The exact stderr from his phone. */
    private static final String HIS_LOG =
            "WARNING: [youtube] timed out. Retrying (1/3)...\n"
            + "WARNING: [youtube] timed out. Retrying (2/3)...\n"
            + "WARNING: [youtube] timed out. Retrying (3/3)...\n"
            + "WARNING: [youtube] nJVVy0XAK7I: Unable to download webpage: timed out (caused by TransportError('timed out')). Giving up after 3 retries\n"
            + "ERROR: [youtube] nJVVy0XAK7I: Sign in to confirm you\u2019re not a bot. Use --cookies-from-browser or --cookies for the authentication.\n";

    @Test
    public void recognisesHisExactFailure() {
        assertTrue(Downloader.isYouTubeBlock(HIS_LOG));
    }

    @Test
    public void recognisesTheTimeoutSideOfIt() {
        assertTrue(Downloader.isYouTubeTimeout(HIS_LOG));
    }

    @Test
    public void doesNotMisfireOnOtherSites() {
        assertFalse(Downloader.isYouTubeBlock(
                "ERROR: [Instagram] x: Requested content is not available, rate-limit reached or login required."));
        assertFalse(Downloader.isYouTubeTimeout(
                "ERROR: [Instagram] x: Requested content is not available"));
        assertFalse(Downloader.isYouTubeBlock(null));
        assertFalse(Downloader.isYouTubeTimeout(""));
    }

    @Test
    public void aPlainYouTubeErrorIsNotABlock() {
        assertFalse(Downloader.isYouTubeBlock("ERROR: [youtube] abc: Video unavailable"));
        assertFalse(Downloader.isYouTubeTimeout("ERROR: [youtube] abc: Video unavailable"));
    }

    @Test
    public void theRotationIsShortAndOrdered() {
        assertArrayEquals(new String[]{"tv", "android_vr", "ios"}, Downloader.youtubeClients());
    }

    @Test
    public void youtubeLinksAreRecognisedAndNothingElseIs() {
        assertTrue(UrlRules.isYouTube("https://www.youtube.com/watch?v=nJVVy0XAK7I"));
        assertTrue(UrlRules.isYouTube("https://youtu.be/aqz-KE-bpKQ"));
        assertTrue(UrlRules.isYouTube("https://m.youtube.com/watch?v=abc"));
        assertFalse(UrlRules.isYouTube("https://www.instagram.com/p/abc/"));
        assertFalse(UrlRules.isYouTube("https://youtube.com.evil.example/watch?v=abc"));
        assertFalse(UrlRules.isYouTube(null));
    }
}
