package com.abdulbaset.basetvideodownloader;

import java.io.File;
import java.io.RandomAccessFile;

/**
 * Reads the real codec fourccs out of an mp4's sample description, without asking the device.
 *
 * MediaExtractor is the obvious source, but it is the phone's parser: on some OEM builds it
 * reports a track it cannot really handle as something it can, or it drops the track entirely.
 * The bytes in the file are the same everywhere, so the conversion decision is made from them.
 */
public final class Mp4Codecs {

    /** What the file says about itself. {@code parsed} false means "could not tell". */
    public static final class Result {
        public final boolean parsed;
        /** Sample entry fourcc of the video track, or null when there is none. */
        public final String video;
        /** Sample entry fourcc of the audio track, or "none" when the file has no audio. */
        public final String audio;
        public final String reason;

        Result(boolean parsed, String video, String audio, String reason) {
            this.parsed = parsed;
            this.video = video;
            this.audio = audio;
            this.reason = reason;
        }

        public static Result unknown(String reason) {
            return new Result(false, null, null, reason);
        }
    }

    private Mp4Codecs() {
    }

    public static Result read(File file) {
        if (file == null || !file.isFile() || file.length() < 16) {
            return Result.unknown("no file");
        }
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long[] moov = findBox(raf, 0, raf.length(), "moov");
            if (moov == null) {
                return Result.unknown("no moov");
            }
            byte[] payload = new byte[(int) Math.min(moov[1], 16L * 1024L * 1024L)];
            raf.seek(moov[0]);
            raf.readFully(payload);
            String video = null;
            String audio = null;
            int offset = 0;
            while (offset + 8 <= payload.length) {
                int size = readInt(payload, offset);
                String type = readType(payload, offset + 4);
                int header = 8;
                if (size == 1) {
                    if (offset + 16 > payload.length) break;
                    long large = readLong(payload, offset + 8);
                    if (large <= 0 || large > payload.length - offset) break;
                    size = (int) large;
                    header = 16;
                } else if (size == 0) {
                    size = payload.length - offset;
                }
                if (size < header || offset + size > payload.length) break;
                if ("trak".equals(type)) {
                    String[] track = readTrack(payload, offset + header, size - header);
                    if (track != null) {
                        if ("vide".equals(track[0]) && video == null) {
                            video = track[1];
                        } else if ("soun".equals(track[0]) && audio == null) {
                            audio = track[1];
                        }
                    }
                }
                offset += size;
            }
            if (video == null && audio == null) {
                return Result.unknown("no tracks");
            }
            return new Result(true, video, audio == null ? "none" : audio, "ok");
        } catch (Exception e) {
            return Result.unknown(e.getClass().getSimpleName());
        }
    }

    /** {handler, sample entry fourcc} for one trak, or null. */
    private static String[] readTrack(byte[] data, int start, int length) {
        String handler = null;
        String fourcc = null;
        int offset = start;
        int end = start + length;
        while (offset + 8 <= end) {
            int size = readInt(data, offset);
            String type = readType(data, offset + 4);
            if (size < 8 || offset + size > end) break;
            int body = offset + 8;
            int bodyLength = size - 8;
            if ("mdia".equals(type)) {
                int inner = body;
                int innerEnd = body + bodyLength;
                while (inner + 8 <= innerEnd) {
                    int innerSize = readInt(data, inner);
                    String innerType = readType(data, inner + 4);
                    if (innerSize < 8 || inner + innerSize > innerEnd) break;
                    if ("hdlr".equals(innerType) && innerSize >= 8 + 12) {
                        handler = readType(data, inner + 8 + 8);
                    } else if ("minf".equals(innerType)) {
                        fourcc = readSampleEntry(data, inner + 8, innerSize - 8);
                    }
                    inner += innerSize;
                }
            }
            offset += size;
        }
        if (handler == null || fourcc == null) return null;
        return new String[]{handler, fourcc};
    }

    private static String readSampleEntry(byte[] data, int start, int length) {
        int offset = start;
        int end = start + length;
        while (offset + 8 <= end) {
            int size = readInt(data, offset);
            String type = readType(data, offset + 4);
            if (size < 8 || offset + size > end) break;
            if ("stbl".equals(type)) {
                int inner = offset + 8;
                int innerEnd = offset + size;
                while (inner + 8 <= innerEnd) {
                    int innerSize = readInt(data, inner);
                    String innerType = readType(data, inner + 4);
                    if (innerSize < 8 || inner + innerSize > innerEnd) break;
                    if ("stsd".equals(innerType) && innerSize >= 16) {
                        // version+flags (4), entry count (4), then the first sample entry
                        return readType(data, inner + 8 + 8 + 4);
                    }
                    inner += innerSize;
                }
            }
            offset += size;
        }
        return null;
    }

    private static long[] findBox(RandomAccessFile raf, long start, long end, String wanted) throws Exception {
        long offset = start;
        while (offset + 8 <= end) {
            raf.seek(offset);
            int size = raf.readInt();
            byte[] typeBytes = new byte[4];
            raf.readFully(typeBytes);
            String type = new String(typeBytes, "US-ASCII");
            long header = 8;
            if (size == 1) {
                long large = raf.readLong();
                if (large < 16) return null;
                size = (int) Math.min(large, Integer.MAX_VALUE);
                header = 16;
            } else if (size == 0) {
                size = (int) (end - offset);
            }
            if (size < header) return null;
            if (wanted.equals(type)) {
                return new long[]{offset + header, size - header};
            }
            offset += size;
        }
        return null;
    }

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    private static long readLong(byte[] data, int offset) {
        return ((long) readInt(data, offset) << 32) | (readInt(data, offset + 4) & 0xFFFFFFFFL);
    }

    private static String readType(byte[] data, int offset) {
        if (offset + 4 > data.length) return "";
        return new String(data, offset, 4, java.nio.charset.StandardCharsets.US_ASCII);
    }
}
