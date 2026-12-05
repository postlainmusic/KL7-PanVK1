#include "foundation/abi/postlain_foundation.h"
extern "C" plf_status postlain_group1_reference_consumer(void);
int main() {
    return postlain_group1_reference_consumer() == PLF_OK ? 0 : 1;
}
