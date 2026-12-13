// Spike bridge between a Java harness and a source-built libiperf (ESnet iperf 3.22.1).
// It proves two things on a phone: each client socket is bound to one approved Network, and a
// cancel from another thread stops real traffic and releases the native session.
#include <android/log.h>
#include <android/multinetwork.h>
#include <dirent.h>
#include <errno.h>
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <unistd.h>

#include "iperf_api.h"
#include "net.h"

#define TAG "IPERFSPIKE"
#define MAX_FDS 256

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;
static int g_fds[MAX_FDS];
static ino_t g_inos[MAX_FDS];
static int g_nfds = 0;
static volatile int g_cancel = 0;
static volatile int g_hook_calls = 0;
static volatile int g_bind_failures = 0;
static net_handle_t g_net = 0;

// Called by the patched libiperf on every new client socket, before bind or connect.
static int socket_hook(int fd) {
    if (g_cancel) {
        errno = ECANCELED;
        return -1;
    }
    if (g_net != 0) {
        // Per-socket routing: this socket only, never the whole process.
        if (android_setsocknetwork(g_net, fd) != 0) {
            int e = errno;
            __android_log_print(ANDROID_LOG_WARN, TAG, "android_setsocknetwork failed errno=%d (%s)", e, strerror(e));
            g_bind_failures++;
            errno = e;
            return -1;
        }
    }
    pthread_mutex_lock(&g_mu);
    if (g_nfds < MAX_FDS) {
        struct stat st;
        g_inos[g_nfds] = fstat(fd, &st) == 0 ? st.st_ino : 0;
        g_fds[g_nfds++] = fd;
    }
    pthread_mutex_unlock(&g_mu);
    g_hook_calls++;
    return 0;
}

JNIEXPORT jstring JNICALL
Java_com_ventouxlabs_netlens_core_iperf_NativeIperf_run(JNIEnv *env, jclass cls, jstring jhost, jint port, jint seconds,
                                                   jboolean reverse, jlong netHandle, jint connectTimeoutMs) {
    (void)cls;
    const char *host = (*env)->GetStringUTFChars(env, jhost, NULL);

    g_cancel = 0;
    g_hook_calls = 0;
    g_bind_failures = 0;
    pthread_mutex_lock(&g_mu);
    g_nfds = 0;
    pthread_mutex_unlock(&g_mu);
    g_net = (net_handle_t)netHandle;
    iperf_socket_hook = socket_hook;

    struct iperf_test *t = iperf_new_test();
    if (t == NULL) {
        iperf_socket_hook = NULL;
        (*env)->ReleaseStringUTFChars(env, jhost, host);
        return (*env)->NewStringUTF(env, "ERR|new_test failed");
    }
    iperf_defaults(t);
    iperf_set_test_role(t, 'c');
    iperf_set_test_server_hostname(t, host);
    iperf_set_test_server_port(t, port);
    iperf_set_test_duration(t, seconds);
    iperf_set_test_reverse(t, reverse ? 1 : 0);
    iperf_set_test_json_output(t, 1);
    iperf_set_test_connect_timeout(t, connectTimeoutMs);
    iperf_set_test_num_streams(t, 1);

    int rc = iperf_run_client(t);
    int err = i_errno;
    const char *errstr = rc < 0 ? iperf_strerror(err) : "";
    char *json = iperf_get_test_json_output_string(t);

    char *jsonCopy = strdup(json ? json : "");

    iperf_free_test(t);
    iperf_socket_hook = NULL;
    // libiperf closes sockets only on its normal end path (iperf_client_end). After a cancel or an
    // error, sweep: close a registered fd only if it is still the same socket (same inode).
    int swept = 0;
    pthread_mutex_lock(&g_mu);
    for (int i = 0; i < g_nfds; i++) {
        struct stat st;
        if (g_inos[i] != 0 && fstat(g_fds[i], &st) == 0 && S_ISSOCK(st.st_mode) && st.st_ino == g_inos[i]) {
            close(g_fds[i]);
            swept++;
        }
    }
    pthread_mutex_unlock(&g_mu);
    size_t cap = strlen(jsonCopy) + 512;
    char *out = (char *)malloc(cap);
    snprintf(out, cap, "%d|%d|%d|%s|%d|%d|%d\n%s", rc, g_cancel, err, errstr, g_hook_calls, g_bind_failures, swept,
             jsonCopy);
    free(jsonCopy);
    pthread_mutex_lock(&g_mu);
    g_nfds = 0;
    pthread_mutex_unlock(&g_mu);

    (*env)->ReleaseStringUTFChars(env, jhost, host);
    jstring result = (*env)->NewStringUTF(env, out);
    free(out);
    return result;
}

JNIEXPORT void JNICALL Java_com_ventouxlabs_netlens_core_iperf_NativeIperf_cancel(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    g_cancel = 1;
    pthread_mutex_lock(&g_mu);
    // shutdown wakes a blocked connect-poll, recv or send without closing the descriptor, so
    // libiperf still owns and closes it.
    for (int i = 0; i < g_nfds; i++) shutdown(g_fds[i], SHUT_RDWR);
    pthread_mutex_unlock(&g_mu);
}

JNIEXPORT jint JNICALL Java_com_ventouxlabs_netlens_core_iperf_NativeIperf_openFds(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    DIR *d = opendir("/proc/self/fd");
    if (d == NULL) return -1;
    int n = 0;
    while (readdir(d) != NULL) n++;
    closedir(d);
    return n - 3;  // ".", ".." and the descriptor opendir itself holds
}
