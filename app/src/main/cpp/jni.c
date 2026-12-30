#include "books.h"

#include <jni.h>
#include <string.h>

JNIEXPORT jint JNICALL
Java_com_ann_ebookreader_book_NativeBooks_unpackKindle(JNIEnv *env, jobject self, jint fd, jstring out_dir) {
    (void) self;
    const char *o = (*env)->GetStringUTFChars(env, out_dir, NULL);
    jint code = o ? kindle_unpack(fd, o) : BOOK_ERR_IO;
    if (o) (*env)->ReleaseStringUTFChars(env, out_dir, o);
    return code;
}

struct wants_ctx {
    JNIEnv *env;
    jobject predicate;
    jmethodID test;
};

// Names are passed as raw bytes: they come from the file and may not be valid UTF-8.
static int ask_wants(void *opaque, const char *name) {
    struct wants_ctx *c = opaque;
    jsize len = (jsize) strlen(name);
    jbyteArray bytes = (*c->env)->NewByteArray(c->env, len);
    if (!bytes) return -1;
    (*c->env)->SetByteArrayRegion(c->env, bytes, 0, len, (const jbyte *) name);
    jboolean wanted = (*c->env)->CallBooleanMethod(c->env, c->predicate, c->test, bytes);
    (*c->env)->DeleteLocalRef(c->env, bytes);
    if ((*c->env)->ExceptionCheck(c->env)) return -1;
    return wanted ? 1 : 0;
}

JNIEXPORT jint JNICALL
Java_com_ann_ebookreader_book_NativeBooks_unpackArchive(JNIEnv *env, jobject self, jint fd, jstring out_dir,
                                                        jobject wants) {
    (void) self;
    // Asked of the interface: its name stays the same when the app is made smaller.
    jclass cls = (*env)->FindClass(env, "java/util/function/Predicate");
    if (!cls) return BOOK_ERR_IO;
    struct wants_ctx ctx = {env, wants, (*env)->GetMethodID(env, cls, "test", "(Ljava/lang/Object;)Z")};
    if (!ctx.test) return BOOK_ERR_IO;
    const char *o = (*env)->GetStringUTFChars(env, out_dir, NULL);
    jint code = o ? archive_unpack(fd, o, ask_wants, &ctx) : BOOK_ERR_IO;
    if (o) (*env)->ReleaseStringUTFChars(env, out_dir, o);
    return code;
}
