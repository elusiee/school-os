package com.empuci.school_mgt_system.modules.media.service;

import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AssetValidatorQuestionMediaTest {

    private final AssetValidator validator = new AssetValidator();

    @Test
    void acceptsValidatedAudioAndVideoFormatsForQuestionMedia() {
        AssetValidator.Detected mp3 = validator.validate("listen.mp3",
                new byte[]{'I', 'D', '3', 1, 2, 3}, AssetCategory.QUESTION_MEDIA, 1024);
        AssetValidator.Detected wav = validator.validate("listen.wav",
                new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E'}, AssetCategory.QUESTION_MEDIA, 1024);
        AssetValidator.Detected mp4 = validator.validate("clip.mp4",
                new byte[]{0, 0, 0, 20, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'}, AssetCategory.QUESTION_MEDIA, 1024);
        AssetValidator.Detected webm = validator.validate("clip.webm",
                new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0, 0}, AssetCategory.QUESTION_MEDIA, 1024);

        assertEquals("audio/mpeg", mp3.contentType());
        assertEquals("audio/wav", wav.contentType());
        assertEquals("video/mp4", mp4.contentType());
        assertEquals("video/webm", webm.contentType());
        assertTrue(mp3.inlineSafe());
        assertTrue(mp4.inlineSafe());
    }

    @Test
    void rejectsMismatchedQuestionMediaAndKeepsSvgUnavailable() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "clip.mp4", "<html>not a video</html>".getBytes(), AssetCategory.QUESTION_MEDIA, 1024));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "diagram.svg", "<svg></svg>".getBytes(), AssetCategory.QUESTION_MEDIA, 1024));
    }
}
