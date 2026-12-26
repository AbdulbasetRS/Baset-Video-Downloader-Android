package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CodecReportTest {

    @Test
    public void readsWhatYtDlpSaidAboutTheFile() {
        String out = "[download] 100% of 5.44MiB\n"
                + "BVDCODECS|vp9|aac\n";
        String[] codecs = Downloader.ytdlpCodecs(out);
        assertArrayEquals(new String[]{"vp9", "aac"}, codecs);
    }

    @Test
    public void handlesAnAudioOnlyReport() {
        String[] codecs = Downloader.ytdlpCodecs("BVDCODECS|none|mp4a\n");
        assertEquals("none", codecs[0]);
        assertEquals("mp4a", codecs[1]);
    }

    @Test
    public void missingReportIsNull() {
        assertNull(Downloader.ytdlpCodecs(null));
        assertNull(Downloader.ytdlpCodecs("[download] 100%\n"));
        assertNull(Downloader.ytdlpCodecs("BVDCODECS|only-one-field\n"));
    }
}
