package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConversionDecisionTest {

    private static Mp4Codecs.Result header(String video, String audio) {
        return new Mp4Codecs.Result(true, video, audio, "ok");
    }

    @Test
    public void neverConvertsANonInstagramLink() {
        assertFalse(ConversionDecision.shouldConvert(false, header("vp09", "mp4a"), "vp9", "aac"));
        assertFalse(ConversionDecision.shouldConvert(false, Mp4Codecs.Result.unknown("x"), null, null));
    }

    @Test
    public void convertsVp9OnInstagram() {
        assertTrue(ConversionDecision.shouldConvert(true, header("vp09", "mp4a"), "vp9", "aac"));
        assertTrue(ConversionDecision.shouldConvert(true, header("vp09", "mp4a"), null, null));
    }

    @Test
    public void leavesAnAlreadyPlayableInstagramFileAlone() {
        assertFalse(ConversionDecision.shouldConvert(true, header("avc1", "mp4a"), "avc1.640028", "mp4a.40.2"));
        assertFalse(ConversionDecision.shouldConvert(true, header("avc1", "mp4a"), null, null));
        assertFalse(ConversionDecision.shouldConvert(true, header("avc1", "none"), "avc1", "none"));
    }

    @Test
    public void failsSafeWhenTheHeaderCannotBeRead() {
        assertTrue(ConversionDecision.shouldConvert(true, Mp4Codecs.Result.unknown("no moov"), null, null));
        assertTrue(ConversionDecision.shouldConvert(true, Mp4Codecs.Result.unknown("no moov"), "avc1", "mp4a"));
        assertTrue(ConversionDecision.shouldConvert(true, null, null, null));
    }

    @Test
    public void convertsWhenTheAudioIsNotAac() {
        assertTrue(ConversionDecision.shouldConvert(true, header("avc1", "Opus"), "avc1", "opus"));
        assertTrue(ConversionDecision.shouldConvert(true, header("avc1", null), "avc1", null));
    }

    @Test
    public void convertsWhenTheTwoSignalsDisagree() {
        assertTrue(ConversionDecision.shouldConvert(true, header("avc1", "mp4a"), "vp9", "aac"));
        assertTrue(ConversionDecision.shouldConvert(true, header("avc1", "mp4a"), "avc1", "opus"));
    }

    @Test
    public void convertsHevcAndAv1Too() {
        assertTrue(ConversionDecision.shouldConvert(true, header("hvc1", "mp4a"), "hevc", "aac"));
        assertTrue(ConversionDecision.shouldConvert(true, header("av01", "mp4a"), "av01", "aac"));
    }
}
