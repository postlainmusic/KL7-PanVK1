#include "controllers/master/postlain_controller.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(x) do {if (!(x)) {fprintf(stderr,"FAIL %s:%d: %s\n",__FILE__,__LINE__,#x);abort();}}while(0)

typedef struct fixture {
    char trace[64]; size_t size; char tag; int fail_start;
} fixture;
static plf_string_view s(const char* str) { plf_string_view v={str,strlen(str)};return v; }
static char global_order[128]; static size_t global_size=0;
static void mark(fixture* f,char t) {
    CHECK(f->size + 1 < sizeof f->trace);f->trace[f->size++]=t;f->trace[f->size]=0;
    if (f->tag) {
        CHECK(global_size + 2 < sizeof global_order);
        global_order[global_size++]=f->tag;
        global_order[global_size++]=t;
        global_order[global_size]=0;
    }
}
static plf_status init(void* u,plf_context* core) {fixture* f=u;CHECK(core);mark(f,'i');return PLF_OK;}
static plf_status start(void* u,plf_context* core) {fixture* f=u;CHECK(core);mark(f,'s');return f->fail_start? PLF_INTERNAL_ERROR:PLF_OK;}
static plf_status stop(void* u,plf_context* core) {fixture* f=u;CHECK(core);mark(f,'t');return PLF_OK;}
static plf_status shutdown(void* u,plf_context* core) {fixture* f=u;CHECK(core);mark(f,'d');return PLF_OK;}
static int cleanup_failures;
static plf_status flaky_shutdown(void* u,plf_context* core) {
    fixture* f=u;CHECK(core);mark(f,'d');
    if (cleanup_failures > 0) { --cleanup_failures; return PLF_TIMEOUT; }
    return PLF_OK;
}
static plm_module_descriptor descriptor(const char* name,fixture* f,const plm_dependency* deps,size_t n) {
    plm_module_descriptor d={0};d.struct_size=sizeof d;d.contract_major=PLM_CONTRACT_MAJOR;
    d.module_id=s(name);d.module_version.major=1;d.module_version.minor=2;
    d.dependencies=deps;d.dependency_count=n;d.user=f;d.initialize=init;d.start=start;d.stop=stop;d.shutdown=shutdown;
    return d;
}
int main(void) {
    const plc_api_v1* a=plc_get_api(1,0);
    CHECK(a && a->struct_size==sizeof *a && a->major==1);
    CHECK(!plc_get_api(2,0) && plc_get_api(1,1) && !plc_get_api(1,2));
    plc_controller* ctrl=0;CHECK(a->create(0,&ctrl)==PLF_OK && ctrl);
    fixture base={0}; fixture app={0};base.tag='B';app.tag='A';
    plm_dependency req={0};req.module_id=s("core");req.minimum.major=1;req.minimum.minor=1;
    plm_module_descriptor app_desc=descriptor("app",&app,&req,1);
    plm_module_descriptor core_desc=descriptor("core",&base,0,0);
    CHECK(a->register_module(ctrl,&app_desc)==PLF_OK);
    CHECK(a->register_module(ctrl,&core_desc)==PLF_OK);
    CHECK(a->register_module(ctrl,&core_desc)==PLF_ALREADY_EXISTS);
    CHECK(a->registered_count(ctrl)==2);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(strcmp(base.trace,"is")==0 && strcmp(app.trace,"is")==0);
    CHECK(strcmp(global_order,"BiBsAiAs")==0);
    plm_module_state state=0;CHECK(a->get_state(ctrl,s("app"),&state)==PLF_OK && state==PLM_ACTIVE);
    CHECK(a->register_module(ctrl,&core_desc)==PLF_INVALID_STATE);
    CHECK(a->activate_all(ctrl)==PLF_INVALID_STATE);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    CHECK(strcmp(base.trace,"istd")==0 && strcmp(app.trace,"istd")==0);
    CHECK(strcmp(global_order,"BiBsAiAsAtAdBtBd")==0);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    a->destroy(ctrl);
    // Missing required dependency rejects atomically, before callbacks.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture missing={0};plm_module_descriptor d=descriptor("app",&missing,&req,1);
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_NOT_FOUND && missing.size==0);
    a->destroy(ctrl);
    // Optional dependency missing must not block activation.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture optional={0};req.optional=1;d=descriptor("app",&optional,&req,1);
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);a->destroy(ctrl);
    // Explicit cycle rejected before calling either module.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture aa={0},bb={0};plm_dependency to_b={s("b"),{1,0},0};plm_dependency to_a={s("a"),{1,0},0};
    plm_module_descriptor da=descriptor("a",&aa,&to_b,1), db=descriptor("b",&bb,&to_a,1);
    CHECK(a->register_module(ctrl,&da)==PLF_OK);
    CHECK(a->register_module(ctrl,&db)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INVALID_STATE && aa.size==0 && bb.size==0);a->destroy(ctrl);
    // Rollback reverses activated modules and shuts down failing start.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture good={0},bad={0}; bad.fail_start=1;
    plm_module_descriptor good_desc=descriptor("good",&good,0,0);
    plm_dependency depends={s("good"),{1,0},0};
    plm_module_descriptor bad_desc=descriptor("bad",&bad,&depends,1);
    CHECK(a->register_module(ctrl,&bad_desc)==PLF_OK);
    CHECK(a->register_module(ctrl,&good_desc)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INTERNAL_ERROR);
    CHECK(strcmp(good.trace,"istd")==0 && strcmp(bad.trace,"isd")==0);
    CHECK(a->get_state(ctrl,s("bad"),&state)==PLF_OK && state==PLM_FAILED);
    a->destroy(ctrl);
    // Even initialization failures get best-effort cleanup for partial resources.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture partial={0};d=descriptor("partial",&partial,0,0);
    d.initialize=0;d.start=start;partial.fail_start=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INTERNAL_ERROR);
    CHECK(strcmp(partial.trace,"sd")==0);
    a->destroy(ctrl);
    // Capability and version constraints are enforced before any callbacks.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture limited={0};d=descriptor("hardware",&limited,0,0);d.required_capabilities=2;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INVALID_STATE && limited.size==0);a->destroy(ctrl);
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture old={0},consumer={0};plm_dependency too_new={s("old"),{1,3},0};
    plm_module_descriptor old_desc=descriptor("old",&old,0,0);
    plm_module_descriptor consumer_desc=descriptor("consumer",&consumer,&too_new,1);
    CHECK(a->register_module(ctrl,&old_desc)==PLF_OK);
    CHECK(a->register_module(ctrl,&consumer_desc)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INVALID_STATE && old.size==0);
    a->destroy(ctrl);
    // Failed startup cleanup may be retried without destroying live callbacks.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture deferred={0}; deferred.fail_start=1;
    d=descriptor("deferred",&deferred,0,0);
    d.shutdown=flaky_shutdown; cleanup_failures=2;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INTERNAL_ERROR);
    CHECK(a->destroy_checked(&ctrl,100)==PLF_TIMEOUT && ctrl);
    CHECK(a->destroy_checked(&ctrl,100)==PLF_OK && !ctrl);
    CHECK(strcmp(deferred.trace,"isddd")==0);
    // Retried shutdown must not invoke stop twice on an active module.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture active={0};
    d=descriptor("active",&active,0,0);
    d.shutdown=flaky_shutdown; cleanup_failures=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->stop_all(ctrl)==PLF_TIMEOUT);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    CHECK(strcmp(active.trace,"istdd")==0);
    a->destroy(ctrl);
    puts("controller contracts / lifecycle tests passed");
    return 0;
}
