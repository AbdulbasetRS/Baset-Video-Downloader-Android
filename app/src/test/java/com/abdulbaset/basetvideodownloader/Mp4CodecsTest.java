package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class Mp4CodecsTest {

    private static File fixture(String name) throws Exception {
        File target = File.createTempFile("bvd-" + name, ".mp4");
        target.deleteOnExit();
        try (InputStream in = Mp4CodecsTest.class.getResourceAsStream("/" + name);
             OutputStream out = new FileOutputStream(target)) {
            assertNotNull("fixture " + name, in);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return target;
    }

    @Test
    public void readsARealH264AacFile() throws Exception {
        Mp4Codecs.Result result = Mp4Codecs.read(fixture("h264_aac.mp4"));
        assertTrue(result.parsed);
        assertEquals("avc1", result.video);
        assertEquals("mp4a", result.audio);
    }

    @Test
    public void readsARealVp9File() throws Exception {
        Mp4Codecs.Result result = Mp4Codecs.read(fixture("vp9_aac.mp4"));
        assertTrue(result.parsed);
        assertEquals("vp09", result.video);
        assertEquals("mp4a", result.audio);
    }

    @Test
    public void saysSoWhenItCannotReadTheFile() throws Exception {
        File junk = File.createTempFile("bvd-junk", ".mp4");
        junk.deleteOnExit();
        try (OutputStream out = new FileOutputStream(junk)) {
            out.write(new byte[]{0, 0, 0, 1, 'x', 'y', 'z', 'w'});
        }
        Mp4Codecs.Result result = Mp4Codecs.read(junk);
        assertFalse(result.parsed);
        assertNotNull(result.reason);
    }

    @Test
    public void missingFileIsNotAParse() {
        assertFalse(Mp4Codecs.read(new File("/definitely/not/here.mp4")).parsed);
        assertFalse(Mp4Codecs.read(null).parsed);
    }
}
