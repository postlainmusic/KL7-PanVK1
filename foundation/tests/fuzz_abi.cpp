// Build with Clang -fsanitize=fuzzer,address,undefined for coverage-guided
// fuzzing. CMake only builds the deterministic standalone seed smoke test.
// No credentials, privileged APIs, disk access or external network required.
#include "foundation/abi/postlain_foundation.h"
#include <array>
#include <cstddef>
#include <cstdint>
#ifdef PLF_FUZZ_STANDALONE
#include <cstdio>
#endif

namespace {
void observed(void* opaque, const plf_event*) {
    ++*static_cast<uint32_t*>(opaque);
}
plf_string_view bytes_view(const uint8_t* p, size_t n) {
    return {reinterpret_cast<const char*>(p), n};
}
}

extern "C" int LLVMFuzzerTestOneInput(const uint8_t* data, size_t length) {
    if (!data || length == 0 || length > 4096) return 0;
    const plf_api_v1* api = plf_get_api(1, 6);
    if (!api) return 0;
    plf_context* ctx = nullptr;
    if (api->context_create(&ctx) != PLF_OK) return 0;
    plf_arena* arena = nullptr;
    const auto arena_status = api->arena_create(1024, &arena);
    if (arena_status != PLF_OK) arena = nullptr;
    uint32_t observed_events = 0;
    int borrowed_service = 1;
    std::array<uint64_t, 8> subscriptions{};
    size_t nsubs = 0;
    size_t i = 0;
    while (i + 2 < length) {
        const uint8_t op = data[i++];
        const size_t key_len = 1 + (data[i++] & 15u);
        if (key_len > length - i) break;
        const auto key = bytes_view(data + i, key_len);
        i += key_len;
        const auto val = bytes_view(data + (i < length ? i : length), 0);
        switch (op % 13u) {
            case 0: (void)api->config_set(ctx, key, val); break;
            case 1: {
                char buffer[64]{};
                size_t required = 0;
                (void)api->config_get(ctx, key, buffer, sizeof(buffer), &required);
                break;
            }
            case 2: (void)api->config_erase(ctx, key); break;
            case 3: {
                plf_config_value setting{};
                setting.kind = (op & 32u) ? PLF_CONFIG_I64 : PLF_CONFIG_BOOL;
                setting.data.boolean = op & 1u;
                (void)api->config_set_typed(ctx, key, &setting);
                break;
            }
            case 4: {
                plf_config_value setting{};
                (void)api->config_get_typed(ctx, key, &setting);
                break;
            }
            case 5: (void)api->service_register(ctx, key, &borrowed_service); break;
            case 6: {
                void* out = nullptr;
                (void)api->service_lookup(ctx, key, &out);
                break;
            }
            case 7: (void)api->service_unregister(ctx, key); break;
            case 8: {
                if (nsubs < subscriptions.size()) {
                    uint64_t id = 0;
                    if (api->event_subscribe(ctx, 29, observed, &observed_events, &id) == PLF_OK)
                        subscriptions[nsubs++] = id;
                }
                break;
            }
            case 9: {
                plf_event event{29, nullptr, 0};
                (void)api->event_publish(ctx, &event);
                break;
            }
            case 10: {
                if (nsubs) {
                    (void)api->event_unsubscribe_wait(ctx, subscriptions[--nsubs]);
                }
                break;
            }
            case 11: {
                if (arena) {
                    void* mem = nullptr;
                    const auto align = size_t{1} << (op & 7u);
                    (void)api->arena_allocate(arena, op & 31u, align, &mem);
                }
                break;
            }
            case 12: {
                if (arena) (void)api->arena_reset(arena);
                break;
            }
        }
    }
    while (nsubs) (void)api->event_unsubscribe_wait(ctx, subscriptions[--nsubs]);
    if (arena) api->arena_destroy(arena);
    api->context_destroy(ctx);
    return 0;
}

#ifdef PLF_FUZZ_STANDALONE
int main() {
    constexpr std::array<uint8_t, 40> seed{{
        0,1,'a', 1,1,'a', 3,1,'a', 4,1,'a', 5,1,'a', 6,1,'a',
        8,1,'a', 9,1,'a', 10,1,'a', 11,1,'a', 12,1,'a', 7,1,'a',
        2,1,'a', 0,1,'a'
    }};
    (void)LLVMFuzzerTestOneInput(seed.data(), seed.size());
    uint32_t state = 0x31415926u;
    std::array<uint8_t, 128> fuzz{};
    for (int iteration = 0; iteration < 1024; ++iteration) {
        for (auto& byte : fuzz) {
            state ^= state << 13;
            state ^= state >> 17;
            state ^= state << 5;
            byte = static_cast<uint8_t>(state);
        }
        (void)LLVMFuzzerTestOneInput(fuzz.data(), fuzz.size());
    }
    return 0;
}
#endif
