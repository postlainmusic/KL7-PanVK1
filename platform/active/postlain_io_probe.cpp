#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#ifdef __ANDROID__
#include <array>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <time.h>
#include <unistd.h>
#endif

extern "C" plf_status plp_io_probe_android(const char* directory,plp_io_probe* out) {
    if(!out || out->struct_size!=sizeof(*out) || !directory || !*directory)
        return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    const size_t dir_len=strnlen(directory,4096);
    if(dir_len==4096 || directory[0]!='/')return PLF_INVALID_ARGUMENT;
    const int dirfd=open(directory,O_RDONLY|O_DIRECTORY|O_CLOEXEC|O_NOFOLLOW);
    if(dirfd<0)return PLF_NOT_FOUND;
    timespec tick{};
    if(clock_gettime(CLOCK_MONOTONIC,&tick)!=0) {
        close(dirfd);return PLF_INTERNAL_ERROR;
    }
    char name[96]{};
    const int n=snprintf(name,sizeof(name),"postlain-io-%ld-%lld.tmp",
        static_cast<long>(getpid()),static_cast<long long>(tick.tv_nsec));
    if(n<=0 || static_cast<size_t>(n)>=sizeof(name)) {
        close(dirfd);return PLF_INTERNAL_ERROR;
    }
    const int fd=openat(dirfd,name,O_RDWR|O_CREAT|O_EXCL|O_CLOEXEC|O_NOFOLLOW,0600);
    if(fd<0){close(dirfd);return PLF_NOT_FOUND;}
    constexpr size_t bytes=65536;
    std::array<uint8_t,bytes> input{},output{};
    for(size_t i=0;i<bytes;++i)input[i]=static_cast<uint8_t>((i*37U)^0x5aU);
    auto ns=[]()->uint64_t{
        timespec t{};
        if(clock_gettime(CLOCK_MONOTONIC,&t)!=0)return 0;
        return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+
               static_cast<uint64_t>(t.tv_nsec);
    };
    bool success=true;
    const uint64_t start=ns();
    size_t written=0;
    while(written<bytes) {
        const ssize_t got=write(fd,input.data()+written,bytes-written);
        if(got<0 && errno==EINTR)continue;
        if(got<=0){success=false;break;}
        written+=static_cast<size_t>(got);
    }
    const uint64_t after_write=ns();
    size_t read_bytes=0;
    if(success){
        while(read_bytes<bytes){
            const ssize_t got=pread(fd,output.data()+read_bytes,
                bytes-read_bytes,static_cast<off_t>(read_bytes));
            if(got<0 && errno==EINTR)continue;
            if(got<=0){success=false;break;}
            read_bytes+=static_cast<size_t>(got);
        }
    }
    const uint64_t after_read=ns();
    const bool integrity=success && input==output;
    const int close_status=close(fd);
    const int unlink_status=unlinkat(dirfd,name,0);
    close(dirfd);
    if(!start || after_write<=start || after_read<=after_write ||
       close_status!=0 || unlink_status!=0 || !integrity)
        return PLF_INTERNAL_ERROR;
    plp_io_probe result{};
    result.struct_size=sizeof(result);
    result.checksum_valid=1;
    result.written_bytes=written;
    result.read_bytes=read_bytes;
    result.write_wall_ns=after_write-start;
    result.read_wall_ns=after_read-after_write;
    *out=result;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
}
