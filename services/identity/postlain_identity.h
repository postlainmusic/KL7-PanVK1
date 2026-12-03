#ifndef POSTLAIN_IDENTITY_H
#define POSTLAIN_IDENTITY_H
#include <stdint.h>
#include <stddef.h>
#ifdef __cplusplus
extern "C" {
#endif
/* Pure offline policy, NOT a login service or cryptographic implementation. */
enum { PLI_WIRE_BYTES = 61, PLI_FREE=1, PLI_PLUS=2, PLI_PRO=3, PLI_ELITE=4, PLI_LIFETIME=5 };
enum { PLI_ANDROID=1, PLI_WINDOWS=2, PLI_MACOS=3, PLI_IOS=4, PLI_LINUX=5 };
enum { PLI_OK=0, PLI_ARGUMENT=1, PLI_UNVERIFIED=2, PLI_INVALID=3,
       PLI_WRONG_DEVICE=4, PLI_CLOCK_ROLLBACK=5, PLI_PAID_EXPIRED=6, PLI_REFRESH_REQUIRED=7 };
typedef int32_t pli_status;
/* Verify exact signed 61-byte wire payload against a pinned trusted public key.
 * A missing verifier MUST fail closed. No test verifier may ship in a real client. */
typedef int (*pli_verify_fn)(const uint8_t* payload, size_t payload_size,
                             const uint8_t* signature, size_t signature_size, void* context);
/* Signed wire V1: ASCII PL1 [0:3], tier [3], platform [4],
 * big-endian issued/synced/paid Unix UTC uint64 at offsets 5/13/21,
 * pseudonymous SHA-256 device binding [29:61]. No raw hardware identifiers.
 * paid=0 for Free/Lifetime; paid>synced for subscription tiers. */
typedef struct pli_request_v1 {
  uint32_t struct_size;
  const uint8_t* payload;
  size_t payload_size;
  const uint8_t* signature;
  size_t signature_size;
  const uint8_t* expected_device_hash; /* 32 bytes */
  uint32_t expected_platform;
  uint64_t now_utc, local_highwater_utc;
} pli_request_v1;
typedef struct pli_decision_v1 {
  uint32_t struct_size, tier, platform;
  uint64_t valid_until_utc, paid_until_utc, remaining_seconds;
} pli_decision_v1;
pli_status pli_evaluate_lease_v1(const pli_request_v1* request, pli_verify_fn verifier,
                                 void* verifier_context, pli_decision_v1* decision);
#ifdef __cplusplus
}
#endif
#endif
