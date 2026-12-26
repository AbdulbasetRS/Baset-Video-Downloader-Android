package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InstagramErrorTest {

    private static final String REAL_INSTAGRAM_LOG =
            "WARNING: [Instagram] DhDdbM6Rbt3: General metadata extraction failed (some metadata might be missing).\n"
            + "WARNING: [Instagram] Main webpage is locked behind the login page. Retrying with embed webpage (some metadata might be missing).\n"
            + "ERROR: [Instagram] DhDdbM6Rbt3: Requested content is not available, rate-limit reached or login required. "
            + "Use --cookies-from-browser or --cookies for the authentication. See https://github.com/yt-dlp/yt-dlp/wiki/FAQ\n";

    @Test
    public void theRealInstagramBlockIsRecognised() {
        assertTrue(Downloader.isInstagramBlocked(REAL_INSTAGRAM_LOG));
    }

    @Test
    public void theLoginWallWarningAloneIsEnough() {
        assertTrue(Downloader.isInstagramBlocked(
                "WARNING: [Instagram] Main webpage is locked behind the login page. Retrying with embed webpage"));
    }

    @Test
    public void otherSitesAreNotTouched() {
        assertFalse(Downloader.isInstagramBlocked(
                "ERROR: [youtube] aqz-KE-bpKQ: Video unavailable. This video is not available"));
        assertFalse(Downloader.isInstagramBlocked(
                "ERROR: unable to download video data: HTTP Error 403: Forbidden"));
        assertFalse(Downloader.isInstagramBlocked(null));
        assertFalse(Downloader.isInstagramBlocked(""));
    }

    @Test
    public void anInstagramErrorThatIsNotABlockIsLeftAlone() {
        assertFalse(Downloader.isInstagramBlocked("ERROR: [Instagram] abc: Video not found"));
    }
}
