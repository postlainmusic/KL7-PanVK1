#include "platform/active/shaders/postlain_checksum_spirv.h"
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#define CHECK(x) do{if(!(x)){std::fprintf(stderr,"SPIR-V ERROR %d\n",__LINE__);std::abort();}}while(0)
int main() {
    using namespace postlain_compute_spirv;
    static_assert(word_count==sizeof(words)/sizeof(words[0]));
    CHECK(words[0]==0x07230203U); /* SPIR-V magic */
    CHECK(words[1]==0x00010000U); /* Vulkan 1.0-compatible SPIR-V 1.0 */
    CHECK(words[3]>0); /* ID bound */
    bool entry=false,local_size=false,shader=false;
    uint32_t offset=5;
    while(offset<word_count) {
        const uint32_t header=words[offset];
        const uint32_t opcode=header&0xffffU;
        const uint32_t length=header>>16;
        CHECK(length>=1 && length<=word_count-offset);
        if(opcode==17 && length>=2 && words[offset+1]==1)shader=true;
        if(opcode==15 && length>=4 && words[offset+1]==5)entry=true; /* GLCompute */
        if(opcode==16 && length>=6 && words[offset+2]==17 &&
           words[offset+3]==64 && words[offset+4]==1 &&
           words[offset+5]==1)local_size=true;
        offset+=length;
    }
    CHECK(offset==word_count && shader && entry && local_size);
    std::puts("Embedded Vulkan 1.0 compute SPIR-V structure PASS");
}
