#include "products/launcher/postlain_launcher.h"
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(e) do {if(!(e)){fprintf(stderr,"FAIL %s:%d %s\n",__FILE__,__LINE__,#e);abort();}}while(0)
static plf_status focus_peak(void* user, const pxe_quad* q) {
    float* value = (float*)user;
    if(q->layer == 2 && q->height < 5.0F && q->width > 30.0F && q->left.r > *value) *value=q->left.r;
    return PLF_OK;
}
int main(void){
 const pll_api_v1* a=pll_get_api(1,0);
 const pxe_api_v1* e=pxe_get_api(1,0);
 CHECK(a && e && a->struct_size==sizeof(*a));
 CHECK(!pll_get_api(2,0) && !pll_get_api(1,1));
 pll_launcher* app=0;CHECK(a->create(0,&app)==PLF_OK && app);
 pll_snapshot s={0};s.struct_size=sizeof(s);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_BOOT && s.boot_progress==0);
 CHECK(a->input(app,PLL_SELECT)==PLF_OK);
 CHECK(a->tick(app,-1)==PLF_INVALID_ARGUMENT);
 CHECK(a->tick(app,NAN)==PLF_INVALID_ARGUMENT);
 CHECK(a->tick(app,0.7F)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_BOOT);
 CHECK(a->tick(app,0.8F)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_BOOT && s.boot_progress==1);
 // Even after 1.5s, a pending scan must not create a temporarily empty Home.
 CHECK(a->tick(app,1.0F)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_BOOT);
 CHECK(a->set_library_count(app,9)==PLF_OK);
 CHECK(a->tick(app,0.0F)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_HOME && s.library_count==9);
 CHECK(a->input(app,PLL_RIGHT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_HOME && s.selected_item==1);
 // HOME Hub follows the same native preview / BACK contract as Library.
 CHECK(a->input(app,PLL_SELECT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.opened_item==1 && s.screen==PLL_HOME);
 CHECK(a->input(app,PLL_RIGHT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.selected_item==1);
 CHECK(a->input(app,PLL_BACK)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.opened_item==0 && s.screen==PLL_HOME);
 CHECK(a->input(app,PLL_DOWN)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_LIBRARY && s.selected_tab==1);
 for(int i=0;i<5;++i) CHECK(a->input(app,PLL_RIGHT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.selected_item==6 && s.visible_start==2);
 CHECK(a->input(app,PLL_SELECT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.opened_item==1);
 CHECK(a->input(app,PLL_BACK)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.opened_item==0 && s.screen==PLL_LIBRARY);
 CHECK(a->set_library_count(app,2)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.selected_item==1 && s.visible_start==0);
 CHECK(a->set_library_count(app,0)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.selected_item==0 && s.visible_start==0);
 CHECK(a->input(app,PLL_DOWN)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_SYSTEM);
 pxe_frame* focus_frame=0;
 CHECK(e->frame_create(640,360,&focus_frame)==PLF_OK);
 float before=0,animated=0,stationary=0,stationary_later=0;
 CHECK(a->draw(app,focus_frame,640,360)==PLF_OK);
 CHECK(e->frame_visit(focus_frame,focus_peak,&before)==PLF_OK);
 CHECK(a->tick(app,0.1F)==PLF_OK);
 CHECK(a->draw(app,focus_frame,640,360)==PLF_OK);
 CHECK(e->frame_visit(focus_frame,focus_peak,&animated)==PLF_OK && animated>before+0.01F);
 CHECK(a->input(app,PLL_SELECT)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.system_reduce_motion==1);
 CHECK(a->draw(app,focus_frame,640,360)==PLF_OK);
 CHECK(e->frame_visit(focus_frame,focus_peak,&stationary)==PLF_OK);
 CHECK(a->tick(app,0.5F)==PLF_OK);
 CHECK(a->draw(app,focus_frame,640,360)==PLF_OK);
 CHECK(e->frame_visit(focus_frame,focus_peak,&stationary_later)==PLF_OK && fabsf(stationary_later-stationary)<0.0001F);
 e->frame_destroy(focus_frame);
 CHECK(a->input(app,PLL_BACK)==PLF_OK);
 CHECK(a->snapshot(app,&s)==PLF_OK && s.screen==PLL_HOME);
 pxe_frame* f=0;CHECK(e->frame_create(64,36,&f)==PLF_OK);
 uint8_t buffer[64*36*4];memset(buffer,0,sizeof buffer);
 CHECK(a->draw(app,f,64,36)==PLF_OK);
 CHECK(e->frame_render_rgba8(f,buffer,64*4,sizeof buffer)==PLF_OK);
 CHECK(buffer[3]==255 && buffer[64*36*4-1]==255);
 CHECK(a->draw(app,f,0,36)==PLF_INVALID_ARGUMENT);
 e->frame_destroy(f);
 CHECK(a->input(app,0)==PLF_INVALID_ARGUMENT);
 a->destroy(app);
 // A valid genuinely empty scan must release the readiness gate.
 pll_launcher* empty=0;
 CHECK(a->create(0,&empty)==PLF_OK && empty);
 CHECK(a->set_library_count(empty,0)==PLF_OK);
 CHECK(a->tick(empty,0.0F)==PLF_OK);
 pll_snapshot e0={0};e0.struct_size=sizeof(e0);
 CHECK(a->snapshot(empty,&e0)==PLF_OK && e0.screen==PLL_HOME && e0.library_count==0);
 a->destroy(empty);
 puts("native launcher boot / navigation / render integration passed");
 return 0;
}
