package org.dromara.gs.dictation.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class GsMockSpeechServiceTest {

    private static GsSpeechService.Audio audio(int sec) {
        return new GsSpeechService.Audio(1L, "local", "k", "audio/webm", sec);
    }

    @Test
    void transcribeReturnsFixedTextWithDuration() {
        GsMockSpeechService s = new GsMockSpeechService();
        GsSpeechService.Result r = s.transcribe(audio(37));
        assertTrue(r.ok());
        assertEquals("（模拟转写）时长约 37 秒的口述内容", r.text());
    }

    @Test
    void organizePrefixesAndStripsFillers() {
        GsMockSpeechService s = new GsMockSpeechService();
        GsSpeechService.Result r = s.organize("嗯 服务员态度很好，然后 就是环境干净啊", "总体评价");
        assertTrue(r.ok());
        assertEquals("【整理】服务员态度很好， 环境干净", r.text());
        assertEquals("【整理】（模拟转写）时长约 5 秒的口述内容", s.organize(s.transcribe(audio(5)).text(), "t").text());
    }

    @Test
    void failingModeFailsBoth() {
        GsMockSpeechService s = new GsMockSpeechService();
        s.setFailing(true);
        assertFalse(s.transcribe(audio(5)).ok());
        assertFalse(s.organize("x", "t").ok());
        s.setFailing(false);
        assertTrue(s.transcribe(audio(5)).ok());
    }
}
