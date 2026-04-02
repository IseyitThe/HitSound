package me.seyit.hitsound.audio;

import javax.sound.sampled.AudioFormat;

record DecodedAudioData(AudioFormat format, byte[] pcmData) {
}
