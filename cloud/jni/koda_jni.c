// The JNI face of Koda Cloud's client (koda-cloud's Rust client/): one call that takes
// the request's JSON bytes and answers the reply's. The client's own C ABI is two
// functions, koda_call and koda_free; this copies the reply into a Java array and frees it,
// so nothing the client allocated outlives the call.

#include <jni.h>
#include <stddef.h>
#include <stdint.h>

uint8_t *koda_call(const uint8_t *request, size_t len, size_t *out_len);
void koda_free(uint8_t *ptr, size_t len);

JNIEXPORT jbyteArray JNICALL
Java_com_ivor_ivormusic_cloud_KodaCloudNative_call(JNIEnv *env, jclass cls, jbyteArray request) {
    (void)cls;
    jsize len = (*env)->GetArrayLength(env, request);
    jbyte *bytes = (*env)->GetByteArrayElements(env, request, NULL);
    if (bytes == NULL) {
        return NULL;
    }
    size_t out_len = 0;
    uint8_t *answer = koda_call((const uint8_t *)bytes, (size_t)len, &out_len);
    // JNI_ABORT: the request is only read, so nothing is copied back.
    (*env)->ReleaseByteArrayElements(env, request, bytes, JNI_ABORT);
    if (answer == NULL) {
        return NULL;
    }
    jbyteArray out = (*env)->NewByteArray(env, (jsize)out_len);
    if (out != NULL) {
        (*env)->SetByteArrayRegion(env, out, 0, (jsize)out_len, (const jbyte *)answer);
    }
    koda_free(answer, out_len);
    return out;
}
