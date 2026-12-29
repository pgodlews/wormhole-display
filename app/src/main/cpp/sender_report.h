#ifndef WORMHOLE_SENDER_REPORT_H
#define WORMHOLE_SENDER_REPORT_H

#include <stdbool.h>
#include <stdint.h>
#include <plist/plist.h>

/* Only these rates cross JNI. A missing or invalid field is distinct from zero. */
typedef struct {
    int encoder, submitted, encoder_drop, queue_drop;
} sender_report_t;

static int sender_fps(plist_t root, const char *key) {
    plist_t node = plist_dict_get_item(root, key);
    if (!PLIST_IS_INT(node)) return -1;
    uint64_t value = 0;
    plist_get_uint_val(node, &value);
    return value <= 1000 ? (int) value : -1;
}

static bool read_sender_report(const unsigned char *payload, uint32_t size, sender_report_t *out) {
    /* Same optional fixed-size trailer as UxPlay. Bound work on the video thread. */
    if (size > 25000) size -= 25000;
    if (!payload || !size || size > 8192) return false;
    plist_t root = NULL;
    bool found = false;
    if (plist_from_bin((const char *) payload, size, &root) == PLIST_ERR_SUCCESS && PLIST_IS_DICT(root)) {
        out->encoder = sender_fps(root, "encoderCurrentFPS");
        out->submitted = sender_fps(root, "submitSurfaceFPS");
        out->encoder_drop = sender_fps(root, "encoderDropFPS");
        out->queue_drop = sender_fps(root, "encoderQueueDropFPS");
        found = out->encoder >= 0 || out->submitted >= 0 || out->encoder_drop >= 0 || out->queue_drop >= 0;
    }
    if (root) plist_free(root);
    return found;
}

#endif
