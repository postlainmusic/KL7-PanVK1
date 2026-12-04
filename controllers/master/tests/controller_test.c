#include "controllers/master/postlain_controller.h"
#include <stdio.h>
#include <stddef.h>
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
static int stop_failures;
static plf_status flaky_stop(void* u,plf_context* core) {
    fixture* f=u;CHECK(core);mark(f,'t');
    if (stop_failures > 0) { --stop_failures; return PLF_TIMEOUT; }
    return PLF_OK;
}
static plf_status suspend_cb(void* u,plf_context* core) {
    fixture* f=u;CHECK(core);mark(f,'p');return PLF_OK;
}
static plf_status resume_cb(void* u,plf_context* core) {
    fixture* f=u;CHECK(core);mark(f,'r');return PLF_OK;
}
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
    CHECK(!plc_get_api(2,0) && plc_get_api(1,1) && plc_get_api(1,2) &&
          plc_get_api(1,3) && plc_get_api(1,4) && plc_get_api(1,5) && plc_get_api(1,6) && !plc_get_api(1,7));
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
    CHECK(a->register_module(ctrl,&core_desc)==PLF_ALREADY_EXISTS);
    CHECK(a->activate_all(ctrl)==PLF_OK); /* Already-active modules are idempotent. */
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
    // Failed stop may not initiate shutdown. Retry must stop before releasing resources.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture stop_retry={0}; d=descriptor("retry_stop",&stop_retry,0,0);
    d.stop=flaky_stop; stop_failures=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->stop_one(ctrl,s("retry_stop"))==PLF_TIMEOUT);
    CHECK(a->get_state(ctrl,s("retry_stop"),&state)==PLF_OK && state==PLM_ACTIVE);
    CHECK(strcmp(stop_retry.trace,"ist")==0);
    CHECK(a->stop_all(ctrl)==PLF_OK && strcmp(stop_retry.trace,"isttd")==0);
    a->destroy(ctrl);
    // Failed shutdown after stop_one retains ownership; checked cleanup retries safely.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture selective_cleanup={0}; d=descriptor("selective",&selective_cleanup,0,0);
    d.shutdown=flaky_shutdown; cleanup_failures=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->stop_one(ctrl,s("selective"))==PLF_TIMEOUT);
    CHECK(a->stop_one(ctrl,s("selective"))==PLF_INVALID_STATE); /* Pending cleanup must not report success. */
    CHECK(a->get_state(ctrl,s("selective"),&state)==PLF_OK && state==PLM_FAILED);
    CHECK(a->destroy_checked(&ctrl,1000)==PLF_OK && !ctrl);
    CHECK(strcmp(selective_cleanup.trace,"istdd")==0);
    // Live revocation stops required dependents but not unrelated/optional consumers.
    CHECK(a->create(2,&ctrl)==PLF_OK);
    fixture provider={0}, mandatory={0}, opt_consumer={0};
    plm_dependency hard={s("provider"),{1,0},0};
    plm_dependency soft={s("provider"),{1,0},1};
    plm_module_descriptor provide=descriptor("provider",&provider,0,0);
    provide.required_capabilities=2;
    plm_module_descriptor must=descriptor("must",&mandatory,&hard,1);
    plm_module_descriptor can=descriptor("can",&opt_consumer,&soft,1);
    CHECK(a->register_module(ctrl,&provide)==PLF_OK);
    CHECK(a->register_module(ctrl,&must)==PLF_OK);
    CHECK(a->register_module(ctrl,&can)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->set_capabilities(ctrl,0)==PLF_OK);
    CHECK(a->get_state(ctrl,s("must"),&state)==PLF_OK && state==PLM_REGISTERED);
    CHECK(a->get_state(ctrl,s("provider"),&state)==PLF_OK && state==PLM_REGISTERED);
    CHECK(a->get_state(ctrl,s("can"),&state)==PLF_OK && state==PLM_ACTIVE);
    CHECK(a->snapshot(ctrl,&(plc_controller_snapshot){.struct_size=sizeof(plc_controller_snapshot)})==PLF_OK);
    CHECK(a->set_capabilities(ctrl,2)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(provider.size==6 && mandatory.size==6 && opt_consumer.size==2);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    a->destroy(ctrl);
    // Revocation must publish the TRUE capabilities even if module stop fails.
    // Repeating the same mask retries containment rather than falsely treating
    // the unchanged mask as a successful no-op.
    CHECK(a->create(2,&ctrl)==PLF_OK);
    fixture fail_closed={0};
    d=descriptor("fail_closed",&fail_closed,0,0);
    d.required_capabilities=2; d.stop=flaky_stop; stop_failures=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->set_capabilities(ctrl,0)==PLF_TIMEOUT);
    plc_controller_snapshot live={0}; live.struct_size=sizeof(live);
    CHECK(a->snapshot(ctrl,&live)==PLF_OK && live.capabilities==0 && live.active_modules==1);
    CHECK(a->activate_one(ctrl,s("fail_closed"))==PLF_INVALID_STATE);
    CHECK(a->resume_one(ctrl,s("fail_closed"))==PLF_INVALID_STATE);
    CHECK(a->set_capabilities(ctrl,0)==PLF_OK);
    CHECK(a->get_state(ctrl,s("fail_closed"),&state)==PLF_OK && state==PLM_REGISTERED);
    CHECK(a->activate_one(ctrl,s("fail_closed"))==PLF_INVALID_STATE);
    CHECK(a->set_capabilities(ctrl,2)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("fail_closed"))==PLF_OK);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    a->destroy(ctrl);
    // ABI 1.1 module callbacks suspend dependents first and resume prerequisites first.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture suspended_base={0}, suspended_app={0};
    plm_dependency suspend_dep={s("sbase"),{1,0},0};
    plm_module_descriptor sb=descriptor("sbase",&suspended_base,0,0);
    plm_module_descriptor sa=descriptor("sapp",&suspended_app,&suspend_dep,1);
    sb.contract_minor=1; sa.contract_minor=1;
    sb.suspend=suspend_cb; sb.resume=resume_cb;
    sa.suspend=suspend_cb; sa.resume=resume_cb;
    CHECK(a->register_module(ctrl,&sa)==PLF_OK);
    CHECK(a->register_module(ctrl,&sb)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("sapp"))==PLF_OK);
    CHECK(a->suspend_one(ctrl,s("sbase"))==PLF_OK);
    CHECK(a->get_state(ctrl,s("sapp"),&state)==PLF_OK && state==PLM_SUSPENDED);
    CHECK(a->get_state(ctrl,s("sbase"),&state)==PLF_OK && state==PLM_SUSPENDED);
    CHECK(a->activate_one(ctrl,s("sapp"))==PLF_INVALID_STATE);
    CHECK(a->resume_one(ctrl,s("sapp"))==PLF_OK);
    CHECK(strcmp(suspended_base.trace,"ispr")==0);
    CHECK(strcmp(suspended_app.trace,"ispr")==0);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    a->destroy(ctrl);
    // An old-layout v1.0 descriptor has no suspend callbacks and stays safe.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture legacy={0}; d=descriptor("legacy",&legacy,0,0);
    d.struct_size=(uint32_t)offsetof(plm_module_descriptor,suspend);
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_OK);
    CHECK(a->suspend_one(ctrl,s("legacy"))==PLF_INVALID_STATE);
    CHECK(a->get_state(ctrl,s("legacy"),&state)==PLF_OK && state==PLM_ACTIVE);
    a->destroy(ctrl);
    // Recovery requires a caller event, bounded backoff, and a cleaned failed module.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture recovery_fixture={0}; recovery_fixture.fail_start=1;
    d=descriptor("recover",&recovery_fixture,0,0);
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    CHECK(a->activate_all(ctrl)==PLF_INTERNAL_ERROR);
    plc_recovery_request rr={0}; rr.struct_size=sizeof(rr);
    rr.max_attempts=3;rr.attempt=1;rr.safety_allowed=1;rr.dependencies_ready=1;
    rr.base_backoff_ticks=10;rr.max_backoff_ticks=100;rr.last_failure_tick=50;rr.now_tick=60;
    plc_recovery_decision rd={0}; rd.struct_size=sizeof(rd);
    recovery_fixture.fail_start=0;
    CHECK(a->recover_one(ctrl,s("recover"),&rr,&rd)==PLF_OK && rd.action==PLC_RECOVERY_RETRY);
    CHECK(a->get_state(ctrl,s("recover"),&state)==PLF_OK && state==PLM_ACTIVE);
    CHECK(a->stop_all(ctrl)==PLF_OK);
    a->destroy(ctrl);
    // Versioned host observation: unknown/permission revocations fail closed,
    // stale generations and same-generation payload mutations are rejected.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture observed_fixture={0};
    d=descriptor("observed",&observed_fixture,0,0);
    d.required_capabilities=2;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    plc_capability_snapshot cs={0}; cs.struct_size=sizeof(cs);
    cs.generation=10; cs.known=2; cs.hardware=2; cs.os_supported=2;
    cs.permitted=2; cs.runtime_available=2;
    plc_capability_snapshot returned={0}; returned.struct_size=sizeof(returned);
    CHECK(a->get_capability_snapshot(ctrl,&returned)==PLF_NOT_FOUND);
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->get_capability_snapshot(ctrl,&returned)==PLF_OK &&
          returned.generation==10 && returned.permitted==2);
    CHECK(a->activate_one(ctrl,s("observed"))==PLF_OK);
    cs.generation=11; cs.permitted=0;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->get_state(ctrl,s("observed"),&state)==PLF_OK && state==PLM_REGISTERED);
    CHECK(a->snapshot(ctrl,&live)==PLF_OK && live.capabilities==0);
    cs.generation=10;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_INVALID_STATE);
    cs.generation=11; cs.permitted=2;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_INVALID_STATE);
    cs.generation=12;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("observed"))==PLF_OK);
    cs.generation=13; cs.known=0;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->snapshot(ctrl,&live)==PLF_OK && live.capabilities==0);
    CHECK(a->set_capabilities(ctrl,2)==PLF_OK);
    CHECK(a->get_capability_snapshot(ctrl,&returned)==PLF_NOT_FOUND);
    CHECK(a->activate_one(ctrl,s("observed"))==PLF_OK);
    a->destroy(ctrl);
    // A lazy reverse dependency graph must rebuild after a new registration.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture cached_provider={0},cached_dependent={0};
    plm_dependency cached_dependency={s("cached_provider"),{1,0},0};
    plm_module_descriptor cached_base=descriptor("cached_provider",&cached_provider,0,0);
    plm_module_descriptor cached_child=descriptor("cached_child",&cached_dependent,&cached_dependency,1);
    CHECK(a->register_module(ctrl,&cached_base)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("cached_provider"))==PLF_OK);
    CHECK(a->stop_one(ctrl,s("cached_provider"))==PLF_OK); // seeds lazy graph
    CHECK(a->register_module(ctrl,&cached_child)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("cached_child"))==PLF_OK);
    CHECK(a->stop_one(ctrl,s("cached_provider"))==PLF_OK);
    CHECK(strcmp(cached_provider.trace,"istdistd")==0);
    CHECK(strcmp(cached_dependent.trace,"istd")==0);
    a->destroy(ctrl);
    // A retried identical observation generation must also retry a failed stop.
    CHECK(a->create(0,&ctrl)==PLF_OK);
    fixture snapshot_stop={0};
    d=descriptor("snapshot_stop",&snapshot_stop,0,0);
    d.required_capabilities=2; d.stop=flaky_stop; stop_failures=1;
    CHECK(a->register_module(ctrl,&d)==PLF_OK);
    cs.generation=20; cs.known=2; cs.permitted=2;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->activate_one(ctrl,s("snapshot_stop"))==PLF_OK);
    cs.generation=21; cs.permitted=0;
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_TIMEOUT);
    CHECK(a->snapshot(ctrl,&live)==PLF_OK && live.capabilities==0);
    CHECK(a->ingest_capabilities(ctrl,&cs)==PLF_OK);
    CHECK(a->get_state(ctrl,s("snapshot_stop"),&state)==PLF_OK && state==PLM_REGISTERED);
    a->destroy(ctrl);
    puts("controller contracts / lifecycle tests passed");
    return 0;
}
