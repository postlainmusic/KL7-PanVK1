#include "sdk/cpp/postlain_foundation.hpp"
#include <atomic>
#include <cstdio>
#include <cstdlib>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "CHECK failed: %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while(0)
#include <string>
#include <thread>
#include <vector>

using postlain::foundation::Context;
using postlain::foundation::view;

static void increment(void* p) { ++(*static_cast<std::atomic<int>*>(p)); }
static void try_idle(void* p) {
    auto* data = static_cast<std::pair<const plf_api_v1*, plf_context*>*>(p);
    CHECK(data->first->task_wait_idle(data->second) == PLF_INVALID_STATE);
}
static void self_unsubscribe(void* p, const plf_event*) {
    auto* data = static_cast<std::pair<Context*, uint64_t>*>(p);
    CHECK(data->first->api()->event_unsubscribe(data->first->native_handle(), data->second) == PLF_OK);
}
int main() {
    Context context;
    CHECK(context.set("profile", "balanced") == PLF_OK);
    Context moved(std::move(context));
    CHECK(context.set("x", "y") == PLF_INVALID_STATE);
    CHECK(moved.api()->major == PLF_ABI_MAJOR && moved.api()->minor == PLF_ABI_MINOR);
    CHECK(moved.supports_minor1());
    CHECK(moved.erase("profile") == PLF_OK);
    std::atomic<int> counter{0};
    const auto* a = moved.api();
    std::vector<std::thread> threads;
    for (int i = 0; i < 4; ++i) threads.emplace_back([&]() {
        for (int j = 0; j < 12; ++j) {
            CHECK(a->task_submit(moved.native_handle(), increment, &counter) == PLF_OK);
        }
    });
    for (auto& thread : threads) thread.join();
    CHECK(moved.wait_idle() == PLF_OK);
    CHECK(counter.load() == 48);
    std::pair<const plf_api_v1*, plf_context*> idle_check{a, moved.native_handle()};
    CHECK(a->task_submit(moved.native_handle(), try_idle, &idle_check) == PLF_OK);
    CHECK(moved.wait_idle() == PLF_OK);
    std::pair<Context*, uint64_t> subscription{&moved, 0};
    CHECK(a->event_subscribe(moved.native_handle(), 1, self_unsubscribe, &subscription, &subscription.second) == PLF_OK);
    plf_event event{1, nullptr, 0};
    CHECK(a->event_publish(moved.native_handle(), &event) == PLF_OK);
    CHECK(a->event_publish(moved.native_handle(), &event) == PLF_OK);
    // Test absent buffer and embedded NUL data without truncating stored value.
    const std::string s("a\0b", 3);
    CHECK(a->config_set(moved.native_handle(), view("binary"), view(s)) == PLF_OK);
    size_t needed = 0;
    CHECK(a->config_get(moved.native_handle(), view("binary"), nullptr, 0, &needed) == PLF_BUFFER_TOO_SMALL && needed == 4);
    char b[4];
    CHECK(a->config_get(moved.native_handle(), view("binary"), b, sizeof b, &needed) == PLF_OK);
    CHECK(std::string(b, 3) == s);
    return 0;
}
