#ifndef POSTLAIN_LAUNCHER_H
#define POSTLAIN_LAUNCHER_H
#include "experience/postlain_experience.h"
#include "controllers/master/postlain_controller.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PLL_ABI_MAJOR = 1, PLL_ABI_MINOR = 0 };
typedef struct pll_launcher pll_launcher;
typedef uint32_t pll_screen;
enum { PLL_BOOT = 0, PLL_HOME = 1, PLL_LIBRARY = 2, PLL_SYSTEM = 3 };
typedef uint32_t pll_action;
enum { PLL_LEFT = 1, PLL_RIGHT = 2, PLL_UP = 3, PLL_DOWN = 4, PLL_SELECT = 5, PLL_BACK = 6 };

typedef struct pll_snapshot {
    uint32_t struct_size;
    pll_screen screen;
    uint32_t selected_tab; /* 0 Home, 1 Library, 2 System */
    uint32_t selected_item;
    uint32_t visible_start;
    uint32_t library_count;
    uint32_t system_reduce_motion; /* user preference in session, not persisted */
    uint32_t opened_item; /* 1 if selected library item is opened in the in-app preview */
    float boot_progress;
} pll_snapshot;

typedef struct pll_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(uint64_t capabilities, pll_launcher** out);
    void (*destroy)(pll_launcher* instance);
    plf_status (*tick)(pll_launcher* instance, float delta_seconds);
    plf_status (*input)(pll_launcher* instance, pll_action action);
    plf_status (*set_library_count)(pll_launcher* instance, uint32_t count);
    plf_status (*snapshot)(pll_launcher* instance, pll_snapshot* out);
    /* Records experience draw commands; caller owns a cleared frame of any size. */
    plf_status (*draw)(pll_launcher* instance, pxe_frame* frame, uint32_t width, uint32_t height);
} pll_api_v1;
PLF_PUBLIC const pll_api_v1* pll_get_api(uint32_t major, uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
