# UxPlay vendor patch inventory

`app/src/main/cpp/uxplay/lib/` is a vendored copy of UxPlay's C core. Keep
downstream changes narrowly scoped and listed here so upgrades remain diffable.
Patched code is marked "Android port" in the source (the public-key getter is
marked "Android JNI addition").

| File | Change |
|---|---|
| `raop.c` / `raop.h` | `raop_get_pk_str` public-key getter; partial-initialization shutdown guard (no `httpd_stop(NULL)`). |
| `raop.h` / `raop_rtp_mirror.c` | Optional `video_report` callback borrows the type `0x05` payload. Android checks the live debug switch before parsing selected sender rates. Without the callback the upstream reporting path is unchanged. |
| `raop_rtp_mirror.c` | H.264/HEVC parameter-set bounds checks; clear previous prepend state before replacing configuration; validate AVCC length/header availability before reads; allocation cap; EOF/allocation/streaming-report cleanup; worker-join ownership (the mirror worker no longer stops/joins itself). |
| `httpd.c` | Join a finished but unjoined worker before freeing it. |
| `byteutils.c` | Alignment-safe (`memcpy`) packet field loads/stores. |
| `raop.c` / `raop.h` | Legacy RAOP ("AirTunes") audio for RSA senders (iTunes, older macOS, some Android AirPlay apps; NOT modern macOS Music — see note): `ANNOUNCE` dispatch, `Apple-Challenge`→`Apple-Response` (RSA), an `rsakey` field, and an `audio_running` callback. |
| `raop_handlers.h` | `raop_handler_announce` (SDP parse, RSA-OAEP AES key, ALAC fmtp) and a legacy Transport-header branch of `raop_handler_setup`. |
| `raop_rtp.c` | Fire the new `audio_running` callback on audio-thread start/exit. |
| `raop_buffer.c` | Allow a NULL AES key (unencrypted legacy session). |
| `dnssdint.h` / `mdnsd/dnssd_mdnsd.c` | Advertise `et=0,1` + `ek=1` (RSA) for legacy audio clients. |
| `global.h` / `mdnsd/dnssd_mdnsd.c` | Advertise an AirPort-Express `am=` on the RAOP record (audio auth selection) while `_airplay` keeps `AppleTV3,2`. |
| `rsakey.c` / `rsakey.h` (new) | AirPort Express RSA key: Apple-Challenge signing (PKCS#1 v1.5) and rsaaeskey decryption (RSA-OAEP), plus padding-tolerant base64. |
| `raop_handlers.h` | PIN mode (`use_pin`) enforcement, which upstream's `-pin` lacks: `pair-setup-pin` refuses to start without a code displayed by `/pair-pin-start` (upstream used "0000"); a displayed random code stays valid for 3 attempts or 60 s and is used up when a sender pairs (upstream used it up on the first attempt, but iOS retypes a wrong code in the same prompt without a new `/pair-pin-start`, so every retry was refused); `pair-verify` admits only the key that completed `pair-setup-pin` on this connection or a `check_register` key, and checks *before* the handshake (upstream checked afterwards, so the rejected key could still finish); `SETUP` requires a finished `pair-verify`; `ANNOUNCE` (legacy RAOP, no pairing) is refused. `register_client` also fires when `pair-setup-pin` succeeds (name NULL), not only at `SETUP`, so a sender that verifies on a new connection is recognized. |
| `pairing.c` / `pairing.h` | `pairing_session_is_verified` and `pairing_session_is_setup_key` helpers for the PIN-mode checks. |
| `raop.c` | Request dispatch hardening: the AirPlay video (HLS) `HTTP/1.1` handlers are dispatched only when HLS support is on (upstream only dropped requests without `CSeq`, so `CSeq` + `HTTP/1.1` reached them with HLS off); a changed `X-Apple-Session-ID` gets 400 instead of `assert(!strcmp(..., NULL))`. |
| `http_handlers.h` | NULL guards for sender input (only reachable with HLS support on): `/scrub?` and `/rate?` without `=`, `/fp-setup2` without a body. |
| `raop_handlers.h` | Length checks before fixed-size copies of sender plist data: `SETUP` `eiv` (16) / `ekey` (72) -> 400; `pair-setup-pin` `proof` (20, the SHA-1 proof length; upstream copied 64), `epk` (32), `authTag` (16) -> 470. Upstream copied the fixed size whatever the field length (heap over-read). |
| `pairing.c` | `pair-setup-pin` step order: `srp_validate_proof` and `srp_confirm_pair_setup` return an error when the SRP state from step 1 is missing (upstream dereferenced NULL), and step 3 is accepted only after step 2 validated the client proof on the same session (`srp_proof_ok`). |
| `http_request.c` / `raop.c` | Header limits: `http_request_header_get_size` measures values as well as names (upstream stepped over the values, so `MAX_HDR_VALUE_LEN` was never applied), and the 431 reply is finished before it is returned (upstream hit `assert(response->complete)`). |
| `mdnsd/dnssd_mdnsd.c` | Build a unique mDNS hostname from `hwaddr` instead of `gethostname()`, which returns "localhost" on Android and caused LAN collisions and misrouted connections across multiple receivers. |
| `pairing.c` | `srp_validate_proof` refuses a client key with `A % N == 0`: `srp_verifier_new` returns NULL for it, which upstream dereferences (remote crash in PIN mode). |
| `crypto.c` / `pairing.c` / `raop_handlers.h` | `pair-verify` with a client X25519 key that has no shared secret (e.g. all zeros) gets 470: `x25519_derive_secret` returns an error (upstream calls `exit()`, so one request from any host on the LAN ended the app), and a failed handshake is no longer answered with uninitialized bytes. |
| `srp.c` / `pairing.c` / `pairing.h` / `crypto.c` / `raop_handlers.h` | PIN pairing memory leaks a sender could repeat without limit (from upstream 60e6430, extended to the error paths): `srp_new_user` frees its salt and verifier and the caller frees the server key; `srp.c` no longer leaks `b` and the `N`/`g` constants; `pk_to_base64` frees its buffer. |
| `pairing.c` | `srp_new_user` accepts a salt or verifier with leading zero bytes (from upstream 28ed70a and 9c7af37); it failed the attempt, about 1 PIN pairing in 128. |
| `pairing.c` | `pairing_session_handshake` frees the keys of an earlier handshake first (from upstream d9e4269); each repeated `pair-verify` step 1 leaked three keys. A failed handshake leaves the session without one. |
| `fairplay_playfair.c` | `fp-setup` refuses a mode outside 0-3 in both messages (the bounds from upstream 6ab8bf6, without its FairPlay v2 support): it indexed the reply table, so any host could read about 36 kB of the library's memory after it, and playfair's key tables. |
| `mirror_buffer.c` | A video frame shorter than the keystream left over from the previous one uses only its own length of it (upstream b1be2bd has this idea but returns after the first byte). It wrote up to 10 bytes past the frame's buffer and lost decryption for the rest of the session. |
| `raop_handlers.h` | A repeated `SETUP` of the mirror stream stops the running mirror thread before the new key is set (from upstream 2b91898); it freed the cipher that thread was using, and the old stream kept running. |
| `raop_ntp.c` | The timing thread checks `running` before its 3 s sleep: a stop signal sent while it waited for a reply was lost, and `raop_ntp_stop` (on the HTTP thread) then blocked every other connection for 3 s. |
| `raop_handlers.h` | A repeated first `SETUP` on a connection destroys the previous audio, mirror and timing sessions (upstream overwrote the pointers and leaked their threads and sockets). |
| `raop_rtp.c` | `raop_rtp_stop` frees the two socket sessions, which own the sockets (from upstream b29411f; each audio session leaked both), and also joins an audio thread that ended by itself. |
| `raop_rtp.c` | A failed receive on the audio control or data socket is ignored (from upstream 4c86094, extended to the data socket); its -1 became a packet length of 4 GB. |
| `raop_rtp_mirror.c` / `raop_rtp.c` / `raop_ntp.c` / `netutils.c` | The mirror data port, the audio data and control ports and the timing port accept only the host that did the `SETUP` (`netutils_same_host`), and a timing reply must be complete. They took connections, packets and clock replies from any host. |
| `http_request.c` | The protocol of a request comes from llhttp's `on_protocol` / `on_version` callbacks (after upstream 69ed4af). `on_url` copied the 8 bytes after the URL, past the received data when the request line arrives in pieces. |
| `httpd.c` | One client can no longer stall the server thread, and with it `httpd_stop`: the first 8 bytes of a request are collected one read per `select` (from upstream d7a088d; it looped until they arrived), a client that stops reading its replies is dropped after 2 s, and a connection with an unfinished request, or none at all since it connected, is closed after 30 s. Connections idle between requests have no limit. |
| `http_request.c` / `httpd.c` | Request size limits, applied while the request arrives: 16 MiB of body (announced or chunked) -> 413, 32 kB of request line and headers -> 431, then the connection is closed. Upstream collected both without a limit, so any host could use up the app's memory. |
| `raop_rtp.c` | `raop_rtp_set_coverart` frees a previous cover art that was not picked up; before audio starts nothing picks it up, and each one leaked. |
| `httpd.c` | The HTTP thread survives a failed `accept` that is not the listening socket's fault (client gone, no file descriptors left) and an interrupted `select`; upstream ended the thread, so the receiver stayed dead until restarted. No `assert` on a client whose IPv6 zone differs from the local one. `run_mutex` is initialized and destroyed (from upstream 5812f84). |
| `raop_handlers.h` | `/pair-pin-start` is refused with 403 unless a PIN is required. Any host on the LAN could otherwise put a code on the screen, and the app in front, at any time. Senders that always pair with a PIN (some MDM-managed devices) need *Require PIN* on. |
| `raop.c` / `raop_handlers.h` | PIN guessing is limited across codes and connections: after 9 attempts without a successful pairing, `/pair-pin-start` (403) and `pair-setup-pin` (470) are refused for 30 s, doubling after every 3 further attempts up to 8 min. A new `/pair-pin-start` used to give 3 fresh attempts at once, so a program could try all codes in minutes. A successful pairing clears the count. |
| `mdnsd/mdnsd.c` / `mdnsd/dnssd_mdnsd.c` | A dot (or backslash) in the service name is escaped and stays inside the instance label. Upstream split the name there, so "Portal 2.0" was advertised as a different, malformed service. |

These are deliberate correctness changes. No upstream-version claim is made;
reconcile each with upstream during the next controlled vendor update. The UxPlay
license is preserved and the `dns_sd` (Bonjour/Avahi) backend stays excluded.

### Note on macOS Music vs iOS audio

iOS/iPadOS Apple Music and other iOS audio work: they use FairPlay v3 fp-setup
(the same handshake as mirroring, version byte `0x03`), which the vendored
`playfair` implements. The decrypted stream is ALAC, decoded by the in-tree
`app/src/main/cpp/alac/` decoder (bit-exact against `afconvert`).

Modern **macOS Music** (tested 26.6) does **not** work: it drives AirPlay-1
audio through its legacy "ITPlayer" path and always sends FairPlay SAP **v2.5**
fp-setup (version byte `0x02`), regardless of the advertised `et`/`ek`, the `am`
model, or the `_airplay` FairPlay feature bits. playfair only answers v3, so
`SendFPSAP` fails on the sender (`-15102`). No open-source FairPlay v2.5
implementation exists, so this cannot be fixed from the receiver side. The RSA
`ANNOUNCE` path above is the correct fallback for the clients that will use it,
but macOS Music will not.

## Upgrading UxPlay

1. Re-vendor `lib/` (keep `mdnsd/`, exclude `dns_sd/`).
2. Re-apply `raop_get_pk_str`, then check each change above against upstream.
3. Run the regression checks:

```sh
./gradlew :app:testDebugUnitTest
GUARD_MALLOC=1 ./scripts/test-native.sh
./scripts/build.sh
```

The native tests (`tests/native/`) drive the real `raop_rtp_mirror.c` loop over
loopback sockets, and `mirror_buffer.c` with frames of every short length, with UBSan in
fail-fast mode; `GUARD_MALLOC=1` adds macOS strict
Guard Malloc. Crypto, NTP and plist are stubbed, so the tests cover parser and lifetime
paths, not live sender compatibility. On a host with a working ASan runtime,
`SANITIZERS=address,undefined ./scripts/test-native.sh` enables ASan as well.
