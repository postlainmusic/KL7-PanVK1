#include "platform/active/shaders/postlain_render_spirv.h"
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#define CHECK(x) do{if(!(x)){std::fprintf(stderr,"RENDER SPIR-V FAIL %d\n",__LINE__);std::abort();}}while(0)
static bool check(const uint32_t* stream,uint32_t count,uint32_t model) {
    if(count<6 || stream[0]!=0x07230203U || stream[1]!=0x00010000U)return false;
    bool found_entry=false,shader=false;
    uint32_t offset=5;
    while(offset<count) {
        const uint32_t n=stream[offset]>>16;
        const uint32_t op=stream[offset]&0xffffU;
        if(n<1 || n>count-offset)return false;
        if(op==17 && n>=2 && stream[offset+1]==1)shader=true;
        if(op==15 && n>=4 && stream[offset+1]==model)found_entry=true;
        offset+=n;
    }
    return offset==count && found_entry && shader;
}
int main() {
    using namespace postlain_render_spirv;
    static_assert(sizeof(vertex)/sizeof(vertex[0])==vertex_word_count);
    static_assert(sizeof(fragment)/sizeof(fragment[0])==fragment_word_count);
    CHECK(check(vertex,vertex_word_count,0)); /* Vertex */
    CHECK(check(fragment,fragment_word_count,4)); /* Fragment */
    std::puts("Original vertex/fragment Vulkan 1.0 SPIR-V structure PASS");
}
