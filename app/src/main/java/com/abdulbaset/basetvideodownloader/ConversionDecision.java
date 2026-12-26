package com.abdulbaset.basetvideodownloader;

/**
 * Whether an Instagram download has to be converted to H.264/AAC.
 *
 * Fail safe, not fail open: a link that is not Instagram is never converted, and an Instagram
 * link is converted unless the evidence positively says the video track is H.264 and the audio
 * is AAC. Missing, unreadable or contradictory evidence converts.
 */
public final class ConversionDecision {

    private ConversionDecision() {
    }

    public static boolean shouldConvert(boolean instagram,
                                        Mp4Codecs.Result header,
                                        String ytdlpVideo,
                                        String ytdlpAudio) {
        if (!instagram) return false;
        if (header == null || !header.parsed) return true;
        if (!isAvc(header.video)) return true;
        if (!isAac(header.audio)) return true;
        if (ytdlpVideo != null && !ytdlpVideo.trim().isEmpty() && !isAvc(ytdlpVideo)) return true;
        if (ytdlpAudio != null && !ytdlpAudio.trim().isEmpty() && !isAac(ytdlpAudio)) return true;
        return false;
    }

    /** avc1 and avc3 are the same H.264 sample entries under different names. */
    static boolean isAvc(String codec) {
        if (codec == null) return false;
        String value = codec.trim().toLowerCase(java.util.Locale.US);
        return value.startsWith("avc1") || value.startsWith("avc3") || value.equals("h264");
    }

    /** mp4a is AAC; "none" is a file with no audio track, which is fine. */
    static boolean isAac(String codec) {
        if (codec == null) return false;
        String value = codec.trim().toLowerCase(java.util.Locale.US);
        if (value.equals("none")) return true;
        return value.startsWith("mp4a") || value.equals("aac");
    }
}
