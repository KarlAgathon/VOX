#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "tinyasr.h"
#include "tinylid.h"

typedef struct {
    tinyasr_models *model;
    tinyasr_session *session;
} Stream;

JNIEXPORT jlong JNICALL Java_dev_vox_Native_open(JNIEnv *e, jobject self,
    jstring path, jstring vad, jstring language, jboolean refine) {
    const char *p = (*e)->GetStringUTFChars(e,path,NULL);
    const char *v = (*e)->GetStringUTFChars(e,vad,NULL);
    const char *l = (*e)->GetStringUTFChars(e,language,NULL);
    Stream *s = calloc(1,sizeof(Stream));
    char err[512] = "Native initialization failed";
    if (s && p && v && l) {
        s->model = tinyasr_load_file(p,v,err,sizeof(err));
        if (s->model) {
            tinyasr_set_threads(s->model,3);
            s->session = tinyasr_session_new(s->model,l,NULL,refine ? 4 : 1,!refine,err,sizeof(err));
        }
    }
    if (p) (*e)->ReleaseStringUTFChars(e,path,p);
    if (v) (*e)->ReleaseStringUTFChars(e,vad,v);
    if (l) (*e)->ReleaseStringUTFChars(e,language,l);
    if (!s || !s->session) {
        if (s) tinyasr_free(s->model);
        free(s);
        if (!(*e)->ExceptionCheck(e))
            (*e)->ThrowNew(e,(*e)->FindClass(e,"java/lang/IllegalStateException"),err);
        return 0;
    }
    return (jlong)(intptr_t)s;
}

JNIEXPORT jbyteArray JNICALL Java_dev_vox_Native_feed(JNIEnv *e, jobject self,
    jlong handle, jfloatArray pcm, jint count) {
    Stream *s = (Stream *)(intptr_t)handle;
    const char *events;
    if (pcm) {
        if (count < 0 || count > (*e)->GetArrayLength(e,pcm)) return NULL;
        float *samples = (*e)->GetFloatArrayElements(e,pcm,NULL);
        if (!samples) return NULL;
        events = tinyasr_session_push(s->session,samples,count);
        (*e)->ReleaseFloatArrayElements(e,pcm,samples,JNI_ABORT);
    } else events = tinyasr_session_finish(s->session);
    if (!events) events = "[]";
    jsize n = strlen(events);
    jbyteArray bytes = (*e)->NewByteArray(e,n);
    if (bytes) (*e)->SetByteArrayRegion(e,bytes,0,n,(const jbyte *)events);
    return bytes;
}

JNIEXPORT void JNICALL Java_dev_vox_Native_close(JNIEnv *e, jobject self,jlong handle) {
    Stream *s = (Stream *)(intptr_t)handle;
    tinyasr_session_free(s->session);
    tinyasr_free(s->model);
    free(s);
}

JNIEXPORT jstring JNICALL Java_dev_vox_Native_detect(JNIEnv *e,jobject self,
    jbyteArray model,jbyteArray vad,jfloatArray pcm,jint count) {
    if (count < 1 || count > (*e)->GetArrayLength(e,pcm)) return NULL;
    jbyte *m = (*e)->GetByteArrayElements(e,model,NULL);
    if (!m) return NULL;
    TinylidModel *lid = tinylid_load((uint8_t *)m,(*e)->GetArrayLength(e,model));
    (*e)->ReleaseByteArrayElements(e,model,m,JNI_ABORT);
    if (!lid) return NULL;
    jbyte *v = (*e)->GetByteArrayElements(e,vad,NULL);
    int ok = v ? tinylid_set_vad(lid,(uint8_t *)v,(*e)->GetArrayLength(e,vad)) : -1;
    if (v) (*e)->ReleaseByteArrayElements(e,vad,v,JNI_ABORT);
    char lang[32] = "";
    if (ok == 0) {
        tinylid_set_threads(lid,3);
        float *samples = (*e)->GetFloatArrayElements(e,pcm,NULL);
        if (samples) {
            ok = tinylid_detect(lid,samples,count,"bs,en,de",lang,sizeof(lang),NULL);
            (*e)->ReleaseFloatArrayElements(e,pcm,samples,JNI_ABORT);
        }
    }
    tinylid_free(lid);
    return ok < 0 ? NULL : (*e)->NewStringUTF(e,lang);
}

extern void *vox_detector(const uint8_t *, size_t);
extern _Bool vox_pause(void *, const float *);
extern void vox_free_detector(void *);

JNIEXPORT jlong JNICALL Java_dev_vox_Native_detector(JNIEnv *e, jobject self, jbyteArray model) {
    jbyte *bytes = (*e)->GetByteArrayElements(e,model,NULL);
    if (!bytes) return 0;
    void *d = vox_detector((uint8_t *)bytes,(*e)->GetArrayLength(e,model));
    (*e)->ReleaseByteArrayElements(e,model,bytes,JNI_ABORT);
    return (jlong)(intptr_t)d;
}

JNIEXPORT jboolean JNICALL Java_dev_vox_Native_pause(JNIEnv *e, jobject self, jlong d, jfloatArray pcm) {
    if (!d || (*e)->GetArrayLength(e,pcm)!=512) return JNI_FALSE;
    float samples[512];
    (*e)->GetFloatArrayRegion(e,pcm,0,512,samples);
    return vox_pause((void *)(intptr_t)d,samples);
}

JNIEXPORT void JNICALL Java_dev_vox_Native_freeDetector(JNIEnv *e, jobject self, jlong d) {
    vox_free_detector((void *)(intptr_t)d);
}
