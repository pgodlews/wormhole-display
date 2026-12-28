/* Frame-by-frame decryption in the vendored mirror_buffer.c must consume one continuous keystream,
 * whatever the frame sizes. The cipher is a stub with a recognizable keystream. */
#include "mirror_buffer.c"

struct aes_ctx_s { uint64_t pos; };
struct sha_ctx_s { int unused; };

static uint8_t keystream(uint64_t pos) { return (uint8_t) ((pos * 167 + (pos >> 8) * 31) ^ 0x5a); }

aes_ctx_t *aes_ctr_init(const uint8_t *key, const uint8_t *iv) { (void) key; (void) iv; return calloc(1, sizeof(aes_ctx_t)); }
void aes_ctr_destroy(aes_ctx_t *ctx) { free(ctx); }
void aes_ctr_start_fresh_block(aes_ctx_t *ctx) { assert(ctx->pos % 16 == 0); }
void aes_ctr_decrypt(aes_ctx_t *ctx, const uint8_t *in, uint8_t *out, int len) {
    assert(len >= 0);
    for (int i = 0; i < len; i++) out[i] = in[i] ^ keystream(ctx->pos++);
}
sha_ctx_t *sha_init(void) { return calloc(1, sizeof(sha_ctx_t)); }
void sha_update(sha_ctx_t *ctx, const uint8_t *in, int len) { (void) ctx; (void) in; (void) len; }
void sha_final(sha_ctx_t *ctx, uint8_t *out, unsigned int *len) { (void) ctx; (void) out; (void) len; }
void sha_reset(sha_ctx_t *ctx) { (void) ctx; }
void sha_destroy(sha_ctx_t *ctx) { free(ctx); }

int main(void) {
    const unsigned char key[16] = {0};
    uint64_t id = 1;
    int frames = 0;
    srand(1);
    for (int run = 0; run < 200; run++) {
        mirror_buffer_t *buffer = mirror_buffer_init(NULL, key);
        uint64_t pos = 0;
        assert(buffer);
        mirror_buffer_init_aes(buffer, &id);
        for (int frame = 0; frame < 100; frame++, frames++) {
            /* 5 bytes is the shortest frame the receive loop passes on */
            int len = 5 + rand() % (run % 2 ? 12 : 60);
            /* exact-size blocks, so that ASan or Guard Malloc sees any overrun */
            unsigned char *in = malloc(len), *out = malloc(len);
            assert(in && out);
            for (int i = 0; i < len; i++) in[i] = (uint8_t) (i + frame) ^ keystream(pos + i);
            mirror_buffer_decrypt(buffer, in, out, len);
            for (int i = 0; i < len; i++) assert(out[i] == (uint8_t) (i + frame));
            pos += len;
            free(in);
            free(out);
        }
        mirror_buffer_destroy(buffer);
    }
    printf("mirror buffer: %d frames ok\n", frames);
    return 0;
}
