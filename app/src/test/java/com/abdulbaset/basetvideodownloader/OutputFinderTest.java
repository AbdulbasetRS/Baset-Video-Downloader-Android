package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;

public class OutputFinderTest {

    private static File make(File dir, String name, long size, long mtime) throws Exception {
        File f = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            byte[] data = new byte[(int) size];
            out.write(data);
        }
        assertTrue(f.setLastModified(mtime));
        return f;
    }

    @Test
    public void findsTheMergedFileNextToIntermediatesAndStaleFiles() throws Exception {
        File dir = Files.createTempDirectory("bvd-work").toFile();
        long started = System.currentTimeMillis() - 5000;
        // an old download of the same video, left behind by an earlier run
        make(dir, "bvd_Video by 3nccz.mp4", 1000, started - 600_000);
        // intermediates yt-dlp writes and then deletes
        make(dir, "bvd_Video by 3nccz.f137.mp4", 4000, started + 1000);
        make(dir, "bvd_Video by 3nccz.f140.m4a", 300, started + 1500);
        make(dir, "bvd_Video by 3nccz.mp4.part", 9000, started + 2000);
        // the merged output: newest and largest of the real candidates
        File merged = make(dir, "bvd_Video by 3nccz.mp4", 5440000, started + 3000);

        File found = OutputFinder.find(dir, started);
        assertEquals(merged.getAbsolutePath(), found.getAbsolutePath());
        assertEquals("Video by 3nccz.mp4", OutputFinder.displayName(found));
    }

    @Test
    public void handlesArabicDotsAndTruncatedTitles() throws Exception {
        File dir = Files.createTempDirectory("bvd-arabic").toFile();
        long started = System.currentTimeMillis() - 5000;
        make(dir, "bvd_old clip.mp4", 10, started - 100_000);
        File arabic = make(dir, "bvd_فيديو عن البرمجة.الجزء الأول.mp4", 700, started + 500);
        File found = OutputFinder.find(dir, started);
        assertEquals(arabic.getAbsolutePath(), found.getAbsolutePath());
        assertEquals("فيديو عن البرمجة.الجزء الأول.mp4", OutputFinder.displayName(found));
    }

    @Test
    public void returnsNullWhenNothingWasWrittenThisRun() throws Exception {
        File dir = Files.createTempDirectory("bvd-empty").toFile();
        long started = System.currentTimeMillis();
        make(dir, "bvd_previous.mp4", 1000, started - 60_000);
        assertNull(OutputFinder.find(dir, started));
    }

    @Test
    public void transientNamesAreRejected() {
        assertTrue(OutputFinder.isTransient("clip.mp4.part"));
        assertTrue(OutputFinder.isTransient("clip.mp4.ytdl"));
        assertTrue(OutputFinder.isTransient("clip.f137.mp4"));
        assertTrue(OutputFinder.isTransient("clip.f140.m4a"));
        assertTrue(!OutputFinder.isTransient("clip.mp4"));
        assertTrue(!OutputFinder.isTransient("Video by 3nccz.mp4"));
    }
}
