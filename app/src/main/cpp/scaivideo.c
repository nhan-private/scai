/*
 * The bridge between SCAI and the video decoders of FFmpeg (LGPL 2.1 or later, used unchanged as shared libraries).
 * They read what the decoder of a phone often cannot: 4:2:2 with 10 bits, All-Intra and ProRes.
 * Built by tools/ffmpeg/build.sh.
 */
#include <jni.h>
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <libavcodec/avcodec.h>
#include <libavutil/log.h>
#include <libavutil/mem.h>
#include <libavutil/pixdesc.h>
#ifdef __ANDROID__
#include <android/native_window_jni.h>
#endif

typedef struct {
    AVCodecContext *codec;
    AVPacket *packet;
    AVFrame *frame;
} Soft;

#define FN(type, name) JNIEXPORT type JNICALL Java_app_scai_core_video_SoftDecoder_##name

static void release(Soft *s) {
    if (!s) return;
    avcodec_free_context(&s->codec);
    av_packet_free(&s->packet);
    av_frame_free(&s->frame);
    av_free(s);
}

/* kind: 0 = H.264, 1 = HEVC, 2 = ProRes. tag: the four letters of the track, only needed for ProRes. Returns 0 when it cannot be opened. */
FN(jlong, open)(JNIEnv *env, jclass cls, jint kind, jbyteArray setup, jint width, jint height, jint tag, jint threads) {
    static const enum AVCodecID ids[] = { AV_CODEC_ID_H264, AV_CODEC_ID_HEVC, AV_CODEC_ID_PRORES };
    (void) cls;
    if (kind < 0 || kind > 2) return 0;
    av_log_set_level(AV_LOG_FATAL);
    const AVCodec *codec = avcodec_find_decoder(ids[kind]);
    Soft *s = codec ? av_mallocz(sizeof(Soft)) : NULL;
    if (!s) return 0;
    s->codec = avcodec_alloc_context3(codec);
    s->packet = av_packet_alloc();
    s->frame = av_frame_alloc();
    if (!s->codec || !s->packet || !s->frame) { release(s); return 0; }
    jsize size = setup ? (*env)->GetArrayLength(env, setup) : 0;
    if (size > 0) {
        s->codec->extradata = av_mallocz((size_t) size + AV_INPUT_BUFFER_PADDING_SIZE);
        if (!s->codec->extradata) { release(s); return 0; }
        (*env)->GetByteArrayRegion(env, setup, 0, size, (jbyte *) s->codec->extradata);
        s->codec->extradata_size = size;
    }
    s->codec->width = width;
    s->codec->height = height;
    s->codec->codec_tag = (unsigned) tag;
    s->codec->thread_count = threads;
    s->codec->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
    s->codec->pkt_timebase = (AVRational) { 1, 1000000 };
    if (avcodec_open2(s->codec, codec, NULL) < 0) { release(s); return 0; }
    return (jlong) (intptr_t) s;
}

/* 1 = taken, 0 = full: take a picture out first, below 0 = an error of FFmpeg. */
FN(jint, send)(JNIEnv *env, jclass cls, jlong h, jobject data, jint offset, jint size, jlong time) {
    Soft *s = (Soft *) (intptr_t) h;
    (void) cls;
    uint8_t *at = (*env)->GetDirectBufferAddress(env, data);
    if (!at || size <= 0) return AVERROR(EINVAL);
    int r = av_new_packet(s->packet, size);
    if (r < 0) return r;
    memcpy(s->packet->data, at + offset, (size_t) size);
    s->packet->pts = time;
    r = avcodec_send_packet(s->codec, s->packet);
    av_packet_unref(s->packet);
    return r == AVERROR(EAGAIN) ? 0 : r < 0 ? r : 1;
}

/* After this the pictures that are still inside come out. */
FN(jint, finish)(JNIEnv *env, jclass cls, jlong h) {
    (void) env; (void) cls;
    int r = avcodec_send_packet(((Soft *) (intptr_t) h)->codec, NULL);
    return r == AVERROR_EOF ? 0 : r;
}

/* 1 = a picture, 0 = none yet, 2 = that was the last one, below 0 = an error. The picture stays valid until the next call. */
FN(jint, receive)(JNIEnv *env, jclass cls, jlong h, jlongArray info) {
    Soft *s = (Soft *) (intptr_t) h;
    (void) cls;
    av_frame_unref(s->frame);
    int r = avcodec_receive_frame(s->codec, s->frame);
    if (r == AVERROR(EAGAIN)) return 0;
    if (r == AVERROR_EOF) return 2;
    if (r < 0) return r;
    const AVFrame *f = s->frame;
    const AVPixFmtDescriptor *d = av_pix_fmt_desc_get(f->format);
    /* Only planes of brightness and colour with 8 to 16 bits; the decoders above give nothing else for video from a camera. */
    if (!d || d->nb_components < 3 || !(d->flags & AV_PIX_FMT_FLAG_PLANAR) || (d->flags & (AV_PIX_FMT_FLAG_RGB | AV_PIX_FMT_FLAG_BE | AV_PIX_FMT_FLAG_HWACCEL)) || f->linesize[0] <= 0) return AVERROR(ENOSYS);
    int full = f->color_range == AVCOL_RANGE_JPEG || f->format == AV_PIX_FMT_YUVJ420P || f->format == AV_PIX_FMT_YUVJ422P || f->format == AV_PIX_FMT_YUVJ444P;
    jlong v[16] = { f->pts, f->width, f->height, d->log2_chroma_w, d->log2_chroma_h, d->comp[0].depth, f->linesize[0], f->linesize[1], f->linesize[2],
        full, f->colorspace, f->color_primaries, f->color_trc, (f->flags & AV_FRAME_FLAG_KEY) != 0, f->decode_error_flags, (f->flags & AV_FRAME_FLAG_CORRUPT) != 0 };
    (*env)->SetLongArrayRegion(env, info, 0, 16, v);
    return 1;
}

/* The brightness (0) or one of the two colours (1, 2) of the picture, without a copy. */
FN(jobject, plane)(JNIEnv *env, jclass cls, jlong h, jint i) {
    const AVFrame *f = ((Soft *) (intptr_t) h)->frame;
    (void) cls;
    const AVPixFmtDescriptor *d = av_pix_fmt_desc_get(f->format);
    if (!d || i < 0 || i > 2 || !f->data[i]) return NULL;
    int rows = i ? AV_CEIL_RSHIFT(f->height, d->log2_chroma_h) : f->height;
    return (*env)->NewDirectByteBuffer(env, f->data[i], (jlong) f->linesize[i] * rows);
}

/* Forgets what is inside, before a jump to another place of the video. */
FN(void, flush)(JNIEnv *env, jclass cls, jlong h) {
    (void) env; (void) cls;
    avcodec_flush_buffers(((Soft *) (intptr_t) h)->codec);
}

FN(void, close)(JNIEnv *env, jclass cls, jlong h) {
    (void) env; (void) cls;
    release((Soft *) (intptr_t) h);
}

static inline float sample(const AVFrame *f, int plane, int x, int y, int wide) {
    const uint8_t *row = f->data[plane] + (ptrdiff_t) f->linesize[plane] * y;
    return wide ? ((const uint16_t *) row)[x] : row[x];
}

/* The picture as red, green, blue and full opacity, one byte each. [m] holds, for the three colours, the parts of the three planes and an offset, all for numbers as the video holds them. */
FN(jint, rgba)(JNIEnv *env, jclass cls, jlong h, jobject out, jfloatArray matrix) {
    const AVFrame *f = ((Soft *) (intptr_t) h)->frame;
    (void) cls;
    const AVPixFmtDescriptor *d = av_pix_fmt_desc_get(f->format);
    uint8_t *to = (*env)->GetDirectBufferAddress(env, out);
    if (!d || !to || (*env)->GetDirectBufferCapacity(env, out) < (jlong) f->width * f->height * 4 || (*env)->GetArrayLength(env, matrix) != 12) return AVERROR(EINVAL);
    float m[12];
    (*env)->GetFloatArrayRegion(env, matrix, 0, 12, m);
    const int wide = d->comp[0].depth > 8, sx = d->log2_chroma_w, sy = d->log2_chroma_h, cw = AV_CEIL_RSHIFT(f->width, sx), ch = AV_CEIL_RSHIFT(f->height, sy);
    for (int y = 0; y < f->height; y++) {
        /* Colours sit on every second pixel from the left and, with 4:2:0, between two lines: the values between them are mixed. */
        float cy = sy ? (y - .5f) / 2 : (float) y;
        int y0 = (int) floorf(cy), y1; float fy = cy - y0;
        y1 = FFMIN(y0 + 1, ch - 1); y0 = FFMAX(y0, 0); y1 = FFMAX(y1, 0);
        for (int x = 0; x < f->width; x++) {
            int x0 = x >> sx, x1 = FFMIN(x0 + 1, cw - 1); float fx = sx ? (x & 1) * .5f : 0;
            float c[3] = { sample(f, 0, x, y, wide), 0, 0 };
            for (int p = 1; p < 3; p++) {
                float a = sample(f, p, x0, y0, wide) * (1 - fx) + sample(f, p, x1, y0, wide) * fx;
                float b = fy > 0 ? sample(f, p, x0, y1, wide) * (1 - fx) + sample(f, p, x1, y1, wide) * fx : a;
                c[p] = a * (1 - fy) + b * fy;
            }
            for (int k = 0; k < 3; k++) {
                float v = m[k * 4] * c[0] + m[k * 4 + 1] * c[1] + m[k * 4 + 2] * c[2] + m[k * 4 + 3];
                *to++ = (uint8_t) (v <= 0 ? 0 : v >= 1 ? 255 : v * 255 + .5f);
            }
            *to++ = 255;
        }
    }
    return 0;
}

#ifdef __ANDROID__
/* Gives the pictures that will be drawn on a surface their size. A decoder chip does this by itself; a surface that is drawn on keeps the size its owner gave it, which can be a single pixel. */
JNIEXPORT jint JNICALL Java_app_scai_core_video_PlanePainter_size(JNIEnv *env, jclass cls, jobject surface, jint width, jint height) {
    (void) cls;
    ANativeWindow *window = surface ? ANativeWindow_fromSurface(env, surface) : NULL;
    if (!window) return -1;
    int r = ANativeWindow_setBuffersGeometry(window, width, height, 0);
    ANativeWindow_release(window);
    return r;
}
#endif

/* "8.1.4", as FFmpeg names itself. */
FN(jstring, version)(JNIEnv *env, jclass cls) {
    (void) cls;
    return (*env)->NewStringUTF(env, av_version_info());
}
