#pragma once
#include "framework/application/abi/postlain_application.h"
namespace postlain::product {
class ExperienceSession final {
public:
 ExperienceSession() noexcept=default; ~ExperienceSession() noexcept;
 ExperienceSession(const ExperienceSession&)=delete; ExperienceSession& operator=(const ExperienceSession&)=delete;
 [[nodiscard]] plf_status create(pfa_application*,const pfa_experience_config&) noexcept;
 [[nodiscard]] plf_status attach(const ple_surface&) noexcept; [[nodiscard]] plf_status detach() noexcept;
 [[nodiscard]] plf_status snapshot(pfa_experience_snapshot&) const noexcept;
 [[nodiscard]] plf_status render(uint64_t,pxc_frame&) noexcept; [[nodiscard]] plf_status present(uint64_t) noexcept;
 [[nodiscard]] plf_status borrow_composition(pxc_runtime*&) noexcept; [[nodiscard]] plf_status destroy() noexcept;
 [[nodiscard]] bool valid()const noexcept{return session_!=nullptr;} [[nodiscard]] bool attached()const noexcept{return attached_;}
 [[nodiscard]] uint64_t generation()const noexcept{return generation_;}
private: const pfa_api_v1* api_=nullptr; pfa_experience* session_=nullptr; uint64_t generation_=0; bool attached_=false;
}; }