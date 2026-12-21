package com.blockhaven.heartbound.client.voice;

import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundLoader;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

/** Реплика спутника: готовый звук (PCM), который звучит из точки, где стоит спутник, и идёт за ним. */
public class VoiceSound extends MovingSoundInstance {
    public static final Identifier ID = Identifier.of("heartbound", "voice");
    private static final SoundEvent EVENT = SoundEvent.of(ID);

    private final Entity source;
    private final Pcm pcm;

    public VoiceSound(Entity source, Pcm pcm, float volume, float pitch) {
        super(EVENT, SoundCategory.VOICE, SoundInstance.createRandom());
        this.source = source;
        this.pcm = pcm;
        this.volume = volume;
        this.pitch = pitch;
        this.repeat = false;
        this.attenuationType = source == null ? AttenuationType.NONE : AttenuationType.LINEAR;
        this.relative = source == null;
        if (source != null) {
            this.x = source.getX();
            this.y = source.getEyeY();
            this.z = source.getZ();
        }
    }

    @Override
    public void tick() {
        if (source == null) return;
        if (source.isRemoved()) {
            setDone();
            return;
        }
        this.x = source.getX();
        this.y = source.getEyeY();
        this.z = source.getZ();
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundLoader loader, Identifier id, boolean repeatInstantly) {
        return CompletableFuture.completedFuture(new PcmStream(pcm));
    }

    /** 16-битный моно звук. */
    public record Pcm(byte[] data, int rate) {
        public double seconds() { return data.length / 2.0 / rate; }
    }

    static final class PcmStream implements AudioStream {
        private final Pcm pcm;
        private int pos;

        PcmStream(Pcm pcm) { this.pcm = pcm; }

        @Override
        public AudioFormat getFormat() {
            return new AudioFormat(pcm.rate(), 16, 1, true, false);
        }

        @Override
        public ByteBuffer read(int size) {
            int left = pcm.data().length - pos;
            if (left <= 0) return null;
            int n = Math.min(left, Math.max(2, size & ~1));
            ByteBuffer bb = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());
            bb.put(pcm.data(), pos, n);
            bb.flip();
            pos += n;
            return bb;
        }

        @Override
        public void close() {}
    }
}
