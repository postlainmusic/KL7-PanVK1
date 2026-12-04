#include "controllers/master/postlain_controller.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(x) do { if(!(x)) {fprintf(stderr,"hot module FAIL %s:%d: %s\n",__FILE__,__LINE__,#x);abort();} } while(0)

typedef struct Fixture {
    int starts, stops, shutdowns, fail_shutdown;
} Fixture;
static plf_string_view sv(const char* v) { plf_string_view s={v,strlen(v)};return s; }
static plf_status start(void* u,plf_context* f) {
    CHECK(f);++((Fixture*)u)->starts;return PLF_OK;
}
static plf_status stop(void* u,plf_context* f) {
    CHECK(f);++((Fixture*)u)->stops;return PLF_OK;
}
static plf_status shutdown(void* u,plf_context* f) {
    Fixture* x=(Fixture*)u;CHECK(f);++x->shutdowns;
    if(x->fail_shutdown>0){--x->fail_shutdown;return PLF_TIMEOUT;}
    return PLF_OK;
}
static plm_module_descriptor desc(const char* id,Fixture* user,
                                   const plm_dependency* dependency) {
    plm_module_descriptor d={0};d.struct_size=sizeof(d);
    d.contract_major=PLM_CONTRACT_MAJOR;d.contract_minor=PLM_CONTRACT_MINOR;
    d.module_id=sv(id);d.module_version.major=1;
    d.dependencies=dependency;d.dependency_count=dependency?1:0;
    d.user=user;d.start=start;d.stop=stop;d.shutdown=shutdown;
    return d;
}
static plm_module_state state(const plc_api_v1* api,plc_controller* c,const char* id) {
    plm_module_state s=99;
    CHECK(api->get_state(c,sv(id),&s)==PLF_OK);return s;
}
int main(void) {
    const plc_api_v1* api=plc_get_api(1,6);
    CHECK(api && api->unregister_module && !plc_get_api(1,7));
    plc_controller* c=NULL;
    CHECK(api->create(0,&c)==PLF_OK);
    Fixture base={0}, child={0};
    plm_dependency req={sv("base"),{1,0},0};
    plm_module_descriptor bd=desc("base",&base,NULL),cd=desc("child",&child,&req);
    CHECK(api->register_module(c,&bd)==PLF_OK);
    CHECK(api->activate_one(c,sv("base"))==PLF_OK && base.starts==1);
    /* Hot registration does not restart the already-active base. */
    CHECK(api->register_module(c,&cd)==PLF_OK && api->registered_count(c)==2);
    CHECK(api->activate_all(c)==PLF_OK && base.starts==1 && child.starts==1);
    CHECK(api->unregister_module(c,sv("base"))==PLF_INVALID_STATE);
    CHECK(state(api,c,"base")==PLM_ACTIVE && state(api,c,"child")==PLM_ACTIVE);
    CHECK(api->unregister_module(c,sv("child"))==PLF_OK);
    CHECK(child.stops==1 && child.shutdowns==1);
    CHECK(api->registered_count(c)==1);
    CHECK(api->unregister_module(c,sv("child"))==PLF_NOT_FOUND);
    CHECK(api->unregister_module(c,sv("base"))==PLF_OK);
    CHECK(base.stops==1 && base.shutdowns==1 && api->registered_count(c)==0);
    Fixture replacement={0};bd=desc("base",&replacement,NULL);
    CHECK(api->register_module(c,&bd)==PLF_OK);
    CHECK(api->activate_one(c,sv("base"))==PLF_OK);
    CHECK(api->unregister_module(c,sv("base"))==PLF_OK);
    CHECK(replacement.stops==1 && replacement.shutdowns==1);
    CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==NULL);

    CHECK(api->create(0,&c)==PLF_OK);
    Fixture provider={0},optional={0};
    plm_dependency soft={sv("provider"),{1,0},1};
    plm_module_descriptor p=desc("provider",&provider,NULL);
    plm_module_descriptor o=desc("optional",&optional,&soft);
    CHECK(api->register_module(c,&p)==PLF_OK);
    CHECK(api->register_module(c,&o)==PLF_OK);
    CHECK(api->activate_all(c)==PLF_OK);
    CHECK(api->unregister_module(c,sv("provider"))==PLF_OK);
    CHECK(state(api,c,"optional")==PLM_ACTIVE);
    CHECK(api->registered_count(c)==1 && provider.stops==1 && optional.stops==0);
    CHECK(api->activate_all(c)==PLF_OK);
    CHECK(api->stop_all(c)==PLF_OK && optional.stops==1);
    CHECK(api->unregister_module(c,sv("optional"))==PLF_OK);
    CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==NULL);

    CHECK(api->create(0,&c)==PLF_OK);
    Fixture flaky={0};flaky.fail_shutdown=1;
    plm_module_descriptor f=desc("flaky",&flaky,NULL);
    CHECK(api->register_module(c,&f)==PLF_OK);
    CHECK(api->activate_all(c)==PLF_OK);
    CHECK(api->unregister_module(c,sv("flaky"))==PLF_TIMEOUT);
    CHECK(api->registered_count(c)==1 && flaky.stops==1 && flaky.shutdowns==1);
    CHECK(api->unregister_module(c,sv("flaky"))==PLF_INVALID_STATE);
    CHECK(api->stop_all(c)==PLF_OK);
    CHECK(flaky.stops==1 && flaky.shutdowns==2);
    CHECK(api->unregister_module(c,sv("flaky"))==PLF_OK && api->registered_count(c)==0);
    CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==NULL);
    puts("hot registration/unregistration, optional preservation and retry PASS");
}
