/* Exercise real binary plists when the host has libplist >= 2.3. */
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "sender_report.h"

static bool parse(plist_t root, uint32_t trailer, sender_report_t *report) {
    char *bytes = NULL;
    uint32_t size = 0;
    assert(plist_to_bin(root, &bytes, &size) == PLIST_ERR_SUCCESS);
    unsigned char *packet = calloc(1, size + trailer);
    assert(packet);
    memcpy(packet, bytes, size);
    plist_mem_free(bytes);
    bool ok = read_sender_report(packet, size + trailer, report);
    free(packet);
    return ok;
}

int main(void) {
    sender_report_t report;
    plist_t root = plist_new_dict();
    plist_dict_set_item(root, "unknown", plist_new_string("ignored"));
    assert(!parse(root, 0, &report));
    plist_dict_set_item(root, "encoderCurrentFPS", plist_new_uint(30));
    plist_dict_set_item(root, "submitSurfaceFPS", plist_new_string("21"));
    plist_dict_set_item(root, "encoderDropFPS", plist_new_int(-2));
    plist_dict_set_item(root, "encoderQueueDropFPS", plist_new_uint(1001));
    assert(parse(root, 0, &report));
    assert(report.encoder == 30 && report.submitted == -1 && report.encoder_drop == -1 && report.queue_drop == -1);
    plist_dict_set_item(root, "submitSurfaceFPS", plist_new_uint(21));
    plist_dict_set_item(root, "encoderDropFPS", plist_new_uint(0));
    plist_dict_set_item(root, "encoderQueueDropFPS", plist_new_uint(1));
    assert(parse(root, 25000, &report));
    assert(report.encoder == 30 && report.submitted == 21 && report.encoder_drop == 0 && report.queue_drop == 1);
    plist_free(root);
    root = plist_new_array();
    assert(!parse(root, 0, &report));
    plist_free(root);
    unsigned char invalid[8193] = {0};
    assert(!read_sender_report(invalid, 0, &report));
    assert(!read_sender_report(invalid, 100, &report));
    assert(!read_sender_report(invalid, sizeof(invalid), &report));
    puts("Sender report tests passed");
    return 0;
}
