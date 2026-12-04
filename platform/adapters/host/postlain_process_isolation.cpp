#include "platform/adapters/host/postlain_process_isolation.h"
#include <chrono>
#include <cstdint>
#include <cstring>
#if defined(_WIN32)
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#include <string>
#elif defined(__APPLE__)
#include <TargetConditionals.h>
#endif
#if (defined(__linux__) && !defined(__ANDROID__)) || \
    (defined(__APPLE__) && !TARGET_OS_IPHONE)
#include <array>
#include <cerrno>
#include <csignal>
#include <spawn.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>
#endif

namespace {
uint64_t monotonic_ns() {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
}
bool bounded_text(const char* s) {
    if(!s)return false;
    for(uint32_t i=0;i<PLP_ISOLATE_MAX_PATH;++i)
        if(!s[i])return i>0;
    return false;
}
#if defined(_WIN32)
std::wstring wide_utf8(const char* input) {
    if(!input)return {};
    int n=MultiByteToWideChar(CP_UTF8,MB_ERR_INVALID_CHARS,input,-1,nullptr,0);
    if(n<=1)return {};
    std::wstring s(static_cast<size_t>(n),L'\0');
    if(MultiByteToWideChar(CP_UTF8,MB_ERR_INVALID_CHARS,input,-1,s.data(),n)!=n)
        return {};
    s.resize(static_cast<size_t>(n)-1);
    return s;
}
bool windows_absolute(const std::wstring& path) {
    return path.size()>=3 &&
           ((path[0]>=L'A' && path[0]<=L'Z') ||
            (path[0]>=L'a' && path[0]<=L'z')) &&
           path[1]==L':' && (path[2]==L'\\' || path[2]==L'/');
}
std::wstring quote(const std::wstring& arg) {
    std::wstring output=L"\"";
    size_t slashes=0;
    for(const auto ch:arg) {
        if(ch==L'\\') {++slashes;continue;}
        if(ch==L'"') {
            output.append(slashes*2+1,L'\\');
            output.push_back(L'"');
        } else {
            output.append(slashes,L'\\');
            output.push_back(ch);
        }
        slashes=0;
    }
    output.append(slashes*2,L'\\');
    output.push_back(L'"');
    return output;
}
#endif
}

extern "C" plf_status plp_host_isolated_run(const plp_isolated_request* input,
                                            plp_isolated_result* out) {
    if(!input || !out || input->struct_size!=sizeof(*input) ||
       out->struct_size!=sizeof(*out) || input->reserved ||
       !input->absolute_executable_utf8 || !input->argv_utf8 ||
       input->argc==0 || input->argc>PLP_ISOLATE_MAX_ARGS ||
       input->timeout_ms==0 || input->timeout_ms>60000 ||
       !bounded_text(input->absolute_executable_utf8))
        return PLF_INVALID_ARGUMENT;
    for(uint32_t i=0;i<input->argc;++i)
        if(!bounded_text(input->argv_utf8[i]))return PLF_INVALID_ARGUMENT;
    plp_isolated_result result{};
    result.struct_size=sizeof(result);
    const uint64_t began=monotonic_ns();
#if defined(_WIN32)
    const std::wstring exe=wide_utf8(input->absolute_executable_utf8);
    if(!windows_absolute(exe))return PLF_INVALID_ARGUMENT;
    std::wstring command;
    for(uint32_t i=0;i<input->argc;++i) {
        const auto arg=wide_utf8(input->argv_utf8[i]);
        if(arg.empty())return PLF_INVALID_ARGUMENT;
        if(!command.empty())command.push_back(L' ');
        command+=quote(arg);
    }
    STARTUPINFOW startup{};startup.cb=sizeof(startup);
    PROCESS_INFORMATION process{};
    if(!CreateProcessW(exe.c_str(),command.data(),nullptr,nullptr,FALSE,
                       CREATE_NO_WINDOW,nullptr,nullptr,&startup,&process))
        return PLF_NOT_FOUND;
    CloseHandle(process.hThread);
    const DWORD wait=WaitForSingleObject(process.hProcess,input->timeout_ms);
    if(wait==WAIT_TIMEOUT) {
        (void)TerminateProcess(process.hProcess,137);
        (void)WaitForSingleObject(process.hProcess,INFINITE);
        result.state=PLP_ISOLATE_TIMEOUT;
    } else if(wait==WAIT_OBJECT_0) {
        DWORD code=0;
        if(!GetExitCodeProcess(process.hProcess,&code)){
            CloseHandle(process.hProcess);return PLF_INTERNAL_ERROR;
        }
        result.exit_code=static_cast<int32_t>(code);
        result.state=code>=0xc0000000UL?
            PLP_ISOLATE_CRASHED:PLP_ISOLATE_EXITED;
    } else {
        (void)TerminateProcess(process.hProcess,137);
        (void)WaitForSingleObject(process.hProcess,INFINITE);
        CloseHandle(process.hProcess);
        return PLF_INTERNAL_ERROR;
    }
    CloseHandle(process.hProcess);
#elif (defined(__linux__) && !defined(__ANDROID__)) || \
      (defined(__APPLE__) && !TARGET_OS_IPHONE)
    if(input->absolute_executable_utf8[0]!='/')return PLF_INVALID_ARGUMENT;
    std::array<char*,PLP_ISOLATE_MAX_ARGS+1> arguments{};
    for(uint32_t i=0;i<input->argc;++i)
        arguments[i]=const_cast<char*>(input->argv_utf8[i]);
    static char minimal_environment[]="LANG=C";
    char* const environment[]={minimal_environment,nullptr};
    pid_t child=-1;
    const int spawned=posix_spawn(&child,input->absolute_executable_utf8,
                                  nullptr,nullptr,arguments.data(),environment);
    if(spawned!=0)return spawned==ENOENT?PLF_NOT_FOUND:PLF_INTERNAL_ERROR;
    const uint64_t deadline=began+
        static_cast<uint64_t>(input->timeout_ms)*1000000ULL;
    int status=0;
    bool timed_out=false;
    for(;;) {
        const pid_t waited=waitpid(child,&status,WNOHANG);
        if(waited==child)break;
        if(waited<0 && errno!=EINTR) {
            (void)kill(child,SIGKILL);
            while(waitpid(child,&status,0)<0 && errno==EINTR){}
            return PLF_INTERNAL_ERROR;
        }
        if(monotonic_ns()>=deadline) {
            timed_out=true;
            (void)kill(child,SIGKILL);
            while(waitpid(child,&status,0)<0 && errno==EINTR){}
            break;
        }
        timespec delay{};delay.tv_nsec=1000000L;
        while(nanosleep(&delay,&delay)<0 && errno==EINTR){}
    }
    if(timed_out)result.state=PLP_ISOLATE_TIMEOUT;
    else if(WIFSIGNALED(status)){
        result.state=PLP_ISOLATE_CRASHED;
        result.termination_signal=WTERMSIG(status);
    } else if(WIFEXITED(status)){
        result.state=PLP_ISOLATE_EXITED;
        result.exit_code=WEXITSTATUS(status);
    } else return PLF_INTERNAL_ERROR;
#else
    /* Android and iOS do not permit unrestricted app executable spawning.
     * The host must explicitly provide a platform-supported process boundary. */
    (void)began;
    return PLF_NOT_FOUND;
#endif
    const uint64_t ended=monotonic_ns();
    result.observed=1;
    result.elapsed_wall_ns=ended>=began?ended-began:0;
    *out=result;
    return PLF_OK;
}

extern "C" plf_status plp_host_isolated_coord_callback(void* user,uint32_t units,
                                                void* scratch,uint64_t bytes) {
    auto* task=static_cast<plp_isolated_coord_task*>(user);
    if(!task || task->struct_size!=sizeof(*task) || task->reserved ||
       units!=1 || scratch || bytes)return PLF_INVALID_ARGUMENT;
    plp_isolated_result result{};result.struct_size=sizeof(result);
    const auto ran=plp_host_isolated_run(&task->request,&result);
    if(ran!=PLF_OK)return ran;
    task->last=result;
    return result.state==PLP_ISOLATE_EXITED && result.exit_code==0?
        PLF_OK:PLF_INTERNAL_ERROR;
}
