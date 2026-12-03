#include "experience/postlain_experience.h"
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(x) do {if (!(x)){fprintf(stderr,"FAILED %s:%d %s\n",__FILE__,__LINE__,#x);abort();}}while(0)
static pxe_color rgba(float r,float g,float b,float a){pxe_color c={r,g,b,a};return c;}
typedef struct visits {int count; int32_t layers[8];} visits;
static plf_status visit(void* user, const pxe_quad* q){
    visits* v=user; CHECK(v->count<8);v->layers[v->count++]=q->layer;return PLF_OK;
}
static plf_status fail_visit(void* user, const pxe_quad* q){(void)user;(void)q;return PLF_NOT_FOUND;}
static plf_status mutation_denied(void* user, const pxe_quad* q){
    (void)q;pxe_frame* frame=user;pxe_quad extra={0};
    CHECK(pxe_get_api(1,0)->frame_add_quad(frame,&extra)==PLF_INVALID_ARGUMENT);
    return PLF_OK;
}
int main(void) {
    const pxe_api_v1* api=pxe_get_api(1,0);
    CHECK(api && api->struct_size==sizeof *api && api->major==1);
    CHECK(pxe_get_api(2,0)==NULL && pxe_get_api(1,1)==NULL);
    CHECK(api->frame_create(0,1,NULL)==PLF_INVALID_ARGUMENT);
    pxe_frame* frame=NULL;
    CHECK(api->frame_create(4,2,&frame)==PLF_OK && frame);
    pxe_color black=rgba(0,0,0,1);
    CHECK(api->frame_clear(frame,black)==PLF_OK);
    pxe_quad q={0};q.x=0;q.y=0;q.width=4;q.height=2;
    q.left=q.right=rgba(1,0,0,1);q.layer=10;
    CHECK(api->frame_add_quad(frame,&q)==PLF_OK);
    q.left=q.right=rgba(0,0,1,0.5F);q.layer=20;
    q.x=1;q.width=2;
    CHECK(api->frame_add_quad(frame,&q)==PLF_OK);
    visits seen={0};CHECK(api->frame_visit(frame,visit,&seen)==PLF_OK);
    CHECK(seen.count==2 && seen.layers[0]==10 && seen.layers[1]==20);
    CHECK(api->frame_visit(frame,mutation_denied,frame)==PLF_OK);
    CHECK(api->frame_visit(frame,fail_visit,NULL)==PLF_NOT_FOUND);
    unsigned char pixels[4*2*4];memset(pixels,0xCD,sizeof pixels);
    CHECK(api->frame_render_rgba8(frame,pixels,4*4,sizeof pixels-1)==PLF_BUFFER_TOO_SMALL);
    CHECK(api->frame_render_rgba8(frame,pixels,4*4,sizeof pixels)==PLF_OK);
    CHECK(pixels[0]==255 && pixels[1]==0 && pixels[2]==0 && pixels[3]==255);
    CHECK(pixels[4]==127 || pixels[4]==128);
    CHECK(pixels[5]==0 && (pixels[6]==127 || pixels[6]==128) && pixels[7]==255);
    CHECK(pixels[12]==255 && pixels[13]==0 && pixels[14]==0);
    CHECK(pixels[20]==127 || pixels[20]==128);
    CHECK(pixels[23]==255);
    q.x=-1;q.width=2;q.layer=-1;q.left=q.right=rgba(0,1,0,1);
    CHECK(api->frame_add_quad(frame,&q)==PLF_OK);
    CHECK(api->frame_render_rgba8(frame,pixels,4*4,sizeof pixels)==PLF_OK);
    CHECK(pixels[0]==255 && pixels[1]==0); /* lower layer is behind opaque red */
    q.width=0;
    CHECK(api->frame_add_quad(frame,&q)==PLF_INVALID_ARGUMENT);
    CHECK(api->frame_clear(frame,rgba(0,0,0,0.5F))==PLF_INVALID_ARGUMENT);
    CHECK(api->frame_clear(frame,rgba(0.1F,0.2F,0.3F,1))==PLF_OK);
    CHECK(api->frame_visit(frame,visit,&seen)==PLF_OK && seen.count==2);
    CHECK(api->frame_clear(frame,black)==PLF_OK);
    q.x=0;q.y=0;q.width=4;q.height=2;q.layer=0;
    q.left=rgba(1,0,0,1);q.right=rgba(0,0,1,1);
    CHECK(api->frame_add_quad(frame,&q)==PLF_OK);
    CHECK(api->frame_render_rgba8(frame,pixels,4*4,sizeof pixels)==PLF_OK);
    CHECK(pixels[0]>200 && pixels[2]<60);
    CHECK(pixels[12]<60 && pixels[14]>200);
    q.layer=0;q.left=q.right=rgba(0,1,0,1);
    CHECK(api->frame_add_quad(frame,&q)==PLF_OK);
    CHECK(api->frame_render_rgba8(frame,pixels,4*4,sizeof pixels)==PLF_OK);
    CHECK(pixels[0]==0 && pixels[1]==255 && pixels[2]==0); /* stable equal-layer order */
    api->frame_destroy(frame);
    float value=-1;
    CHECK(api->motion_sample(0,10,0.5F,PXE_MOTION_LINEAR,&value)==PLF_OK && fabsf(value-5)<0.001F);
    CHECK(api->motion_sample(0,10,0.5F,PXE_MOTION_SMOOTHSTEP,&value)==PLF_OK && fabsf(value-5)<0.001F);
    CHECK(api->motion_sample(0,10,0.5F,PXE_MOTION_EASE_OUT_CUBIC,&value)==PLF_OK && value>8);
    CHECK(api->motion_sample(0,10,2,PXE_MOTION_LINEAR,&value)==PLF_OK && value==10);
    CHECK(api->motion_sample(0,10,NAN,PXE_MOTION_LINEAR,&value)==PLF_INVALID_ARGUMENT);
    uint32_t start=99;
    CHECK(api->focus_window(10,4,0,2,&start)==PLF_OK && start==0);
    CHECK(api->focus_window(10,4,0,4,&start)==PLF_OK && start==1);
    CHECK(api->focus_window(10,4,5,4,&start)==PLF_OK && start==4);
    CHECK(api->focus_window(3,5,100,2,&start)==PLF_OK && start==0);
    CHECK(api->focus_window(3,0,0,0,&start)==PLF_INVALID_ARGUMENT);
    puts("experience frame/motion/focus tests passed");
    return 0;
}
