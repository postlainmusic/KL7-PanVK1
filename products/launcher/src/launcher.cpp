#include "products/launcher/postlain_launcher.h"
#include <algorithm>
#include <cmath>
#include <memory>
#include <new>

struct pll_launcher {
    const plc_api_v1* controller_api = nullptr;
    const pxe_api_v1* experience_api = nullptr;
    plc_controller* controller = nullptr;
    pll_screen screen = PLL_BOOT;
    uint32_t tab = 0;
    uint32_t item = 0;
    uint32_t window = 0;
    uint32_t item_count = 0;
    bool reduce_motion = false;
    bool preview = false;
    bool catalog_ready = false; // distinguishes scanning from a genuine empty library
    float elapsed = 0;
    float focus_motion = 0;
};
namespace {
plf_status session_start(void* user, plf_context* foundation) noexcept {
    if (!user || !foundation) return PLF_INVALID_ARGUMENT;
    const auto* api = plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR);
    if (!api || api->struct_size < sizeof(plf_api_v1)) return PLF_INVALID_STATE;
    constexpr char service[] = "launcher.session";
    return api->service_register(foundation, {service,sizeof(service)-1}, user);
}
plf_status session_shutdown(void* user, plf_context* foundation) noexcept {
    if (!user || !foundation) return PLF_INVALID_ARGUMENT;
    const auto* api = plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR);
    if (!api || api->struct_size < sizeof(plf_api_v1)) return PLF_INVALID_STATE;
    constexpr char service[] = "launcher.session";
    return api->service_unregister(foundation, {service,sizeof(service)-1});
}
plf_status create(uint64_t capabilities, pll_launcher** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    const auto* controller = plc_get_api(PLC_ABI_MAJOR, PLC_ABI_MINOR);
    const auto* experience = pxe_get_api(PXE_ABI_MAJOR, PXE_ABI_MINOR);
    if (!controller || !experience || controller->struct_size < sizeof(plc_api_v1) ||
        experience->struct_size < sizeof(pxe_api_v1)) return PLF_INVALID_STATE;
    try {
        std::unique_ptr<pll_launcher> app(new pll_launcher());
        app->controller_api = controller;
        app->experience_api = experience;
        plf_status status = controller->create(capabilities, &app->controller);
        if (status != PLF_OK) return status;
        // A genuine Master-managed Launcher session exposes its state through Foundation service discovery.
        // Home/Library/System remain UI views, not fake independently runnable modules.
        constexpr char module_id[] = "launcher.session";
        plm_module_descriptor module{};
        module.struct_size = sizeof(module);
        module.contract_major = PLM_CONTRACT_MAJOR;
        module.module_id = {module_id,sizeof(module_id)-1};
        module.module_version = {1,0};
        module.initialize = session_start;
        module.shutdown = session_shutdown;
        module.user = app.get();
        status = controller->register_module(app->controller,&module);
        if (status == PLF_OK) status = controller->activate_all(app->controller);
        if (status != PLF_OK) { controller->destroy(app->controller); app->controller=nullptr; return status; }
        *out = app.release();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
      catch (...) { return PLF_INTERNAL_ERROR; }
}
void destroy(pll_launcher* app) noexcept {
    if (!app) return;
    app->controller_api->destroy(app->controller);
    delete app;
}
plf_status tick(pll_launcher* app, float seconds) noexcept {
    if (!app || !std::isfinite(seconds) || seconds < 0) return PLF_INVALID_ARGUMENT;
    if (app->screen != PLL_BOOT) {
        if (!app->reduce_motion) app->focus_motion = std::fmod(app->focus_motion + std::min(seconds, 0.1F), 1.0F);
        return PLF_OK;
    }
    app->elapsed = std::min(1.5F, app->elapsed + std::min(seconds,1.5F));
    // The platform must deliver the catalog, including a valid empty result, before HOME.
    // No arbitrary timed boot: a fast scan can enter immediately, a slow scan stays in BOOT.
    if (app->catalog_ready) app->screen = PLL_HOME;
    return PLF_OK;
}
plf_status set_library_count(pll_launcher* app, uint32_t count) noexcept {
    if (!app) return PLF_INVALID_ARGUMENT;
    app->item_count = count;
    app->catalog_ready = true;
    if (count == 0) { app->item = 0; app->window = 0; app->preview = false; }
    else {
        app->item = std::min(app->item,count-1);
        const plf_status result = app->experience_api->focus_window(count,5,app->window,app->item,&app->window);
        if (result != PLF_OK) return result;
    }
    return PLF_OK;
}
plf_status input(pll_launcher* app, pll_action action) noexcept {
    if (!app || action < PLL_LEFT || action > PLL_BACK) return PLF_INVALID_ARGUMENT;
    if (app->screen == PLL_BOOT) return PLF_OK; // boot cannot be skipped by accidental input
    if (app->preview) {
        if (action == PLL_BACK) app->preview = false;
        return PLF_OK;
    }
    if (action == PLL_BACK) { app->tab = 0; app->screen = PLL_HOME; return PLF_OK; }
    if (action == PLL_UP) {
        app->tab = (app->tab + 2U)%3U;
        app->screen = static_cast<pll_screen>(app->tab+1U);
    } else if (action == PLL_DOWN) {
        app->tab = (app->tab+1U)%3U;
        app->screen = static_cast<pll_screen>(app->tab+1U);
    } else if (app->screen == PLL_LIBRARY && (action == PLL_LEFT || action == PLL_RIGHT)) {
        if (app->item_count > 0) {
            if (action == PLL_RIGHT && app->item < app->item_count-1) ++app->item;
            if (action == PLL_LEFT && app->item > 0) --app->item;
            const plf_status status = app->experience_api->focus_window(app->item_count,5,app->window,app->item,&app->window);
            if (status != PLF_OK) return status;
        }
    } else if (app->screen == PLL_SYSTEM && action == PLL_SELECT) {
        app->reduce_motion = !app->reduce_motion;
    } else if ((app->screen == PLL_LIBRARY || app->screen == PLL_HOME) &&
               action == PLL_SELECT && app->item_count > 0) {
        app->preview = true; // platform hub; actual external launch still needs explicit user input
    } else if (app->screen == PLL_HOME && (action == PLL_LEFT || action == PLL_RIGHT)) {
        // Same native selection contract drives the restored Home edge-push rail.
        // Tab changes remain UP/DOWN or explicit platform navigation controls.
        if (app->item_count > 0) {
            if (action == PLL_RIGHT && app->item < app->item_count-1) ++app->item;
            if (action == PLL_LEFT && app->item > 0) --app->item;
            const plf_status status = app->experience_api->focus_window(
                app->item_count,7,app->window,app->item,&app->window);
            if (status != PLF_OK) return status;
        }
    }
    return PLF_OK;
}
plf_status snapshot(pll_launcher* app, pll_snapshot* out) noexcept {
    if (!app || !out || out->struct_size != sizeof(pll_snapshot)) return PLF_INVALID_ARGUMENT;
    out->screen = app->screen;
    out->selected_tab = app->tab;
    out->selected_item = app->item;
    out->visible_start = app->window;
    out->library_count = app->item_count;
    out->system_reduce_motion = app->reduce_motion ? 1U : 0U;
    out->opened_item = app->preview ? 1U : 0U;
    out->boot_progress = std::min(1.0F,app->elapsed/1.5F);
    return PLF_OK;
}
pxe_color color(float r,float g,float b,float a=1) noexcept {return {r,g,b,a};}
plf_status quad(pll_launcher* app, pxe_frame* frame, float x,float y,float w,float h,
                pxe_color a,pxe_color b,int layer=0) noexcept {
    pxe_quad q{};q.x=x;q.y=y;q.width=w;q.height=h;q.left=a;q.right=b;q.layer=layer;
    return app->experience_api->frame_add_quad(frame,&q);
}
plf_status draw(pll_launcher* app, pxe_frame* frame, uint32_t width,uint32_t height) noexcept {
    if (!app || !frame || width==0 || height==0) return PLF_INVALID_ARGUMENT;
    const float w=static_cast<float>(width),h=static_cast<float>(height);
    // This is a semantic graphics reference, NOT approved art direction or final text/brand rendering.
    plf_status status=app->experience_api->frame_clear(frame,color(0.015F,0.025F,0.045F));
    if (status != PLF_OK) return status;
    auto add=[&](float x,float y,float qw,float qh,pxe_color a,pxe_color b,int layer=0) {
        if (status==PLF_OK) status=quad(app,frame,x,y,qw,qh,a,b,layer);
    };
    add(0,0,w,h,color(0.035F,0.055F,0.10F),color(0.01F,0.015F,0.04F),0);
    if (app->screen == PLL_BOOT) {
        const float pct=std::min(1.0F,app->elapsed/1.5F);
        add(w*0.20F,h*0.43F,w*0.6F,h*0.16F,color(0.22F,0.25F,0.33F),color(0.045F,0.06F,0.13F),1);
        // Abstract startup indicator: the original metallic P image is not altered or replaced.
        add(w*0.28F,h*0.67F,w*0.44F*pct,h*0.008F,color(0.5F,0.52F,0.62F),color(0.8F,0.85F,0.95F),2);
        return status;
    }
    add(0,0,w,h*0.13F,color(0.085F,0.10F,0.16F),color(0.035F,0.045F,0.09F),1);
    float focus_glow = 0.58F;
    if (!app->reduce_motion) {
        const float phase = app->focus_motion <= 0.5F ? app->focus_motion*2.0F : (1.0F-app->focus_motion)*2.0F;
        const plf_status sample = app->experience_api->motion_sample(0.46F,0.74F,phase,PXE_MOTION_SMOOTHSTEP,&focus_glow);
        if (sample != PLF_OK) return sample;
    }
    for (int i=0;i<3;++i) {
        const float x=w*(0.065F+static_cast<float>(i)*0.16F);
        pxe_color accent=app->tab==static_cast<uint32_t>(i)?color(focus_glow,0.64F,0.78F):color(0.12F,0.15F,0.21F);
        add(x,h*0.098F,w*0.10F,h*0.006F,accent,accent,2);
    }
    if (app->screen == PLL_HOME) {
        add(w*0.06F,h*0.21F,w*0.85F,h*0.54F,color(0.22F,0.27F,0.39F),color(0.055F,0.075F,0.14F),1);
        add(w*0.06F,h*0.82F,w*0.85F,h*0.015F,color(0.25F,0.3F,0.42F),color(0.01F,0.02F,0.05F),1);
    } else if (app->screen == PLL_LIBRARY) {
        const uint32_t remaining=app->item_count>app->window?app->item_count-app->window:0;
        const uint32_t visible=std::min(remaining,5U);
        for(uint32_t i=0;i<visible;++i) {
            const float x=w*(0.06F+static_cast<float>(i)*0.185F);
            const bool selected=app->window+i==app->item;
            add(x,h*0.28F,w*0.16F,h*0.4F,
                selected?color(0.32F,0.39F,0.56F):color(0.12F,0.15F,0.23F),
                selected?color(0.12F,0.17F,0.29F):color(0.045F,0.07F,0.13F),1);
            if(selected) add(x,h*0.7F,w*0.16F,h*0.008F,color(0.68F,0.76F,0.96F),color(0.65F,0.7F,0.88F),2);
        }
        if(app->preview) add(w*0.18F,h*0.17F,w*0.64F,h*0.63F,color(0.30F,0.33F,0.46F),color(0.055F,0.065F,0.13F),5);
    } else if (app->screen == PLL_SYSTEM) {
        add(w*0.08F,h*0.27F,w*0.82F,h*0.17F,color(0.10F,0.13F,0.22F),color(0.04F,0.065F,0.13F),1);
        add(w*0.75F,h*0.31F,w*0.10F,h*0.07F,
            app->reduce_motion?color(0.31F,0.66F,0.58F):color(0.31F,0.32F,0.40F),
            app->reduce_motion?color(0.15F,0.45F,0.42F):color(0.14F,0.16F,0.22F),2);
    }
    return status;
}
const pll_api_v1 API = {sizeof(pll_api_v1),PLL_ABI_MAJOR,PLL_ABI_MINOR,
    create,destroy,tick,input,set_library_count,snapshot,draw};
}
extern "C" PLF_PUBLIC const pll_api_v1* pll_get_api(uint32_t major,uint32_t minimum_minor) {
    return major==PLL_ABI_MAJOR && minimum_minor<=PLL_ABI_MINOR ? &API : nullptr;
}
