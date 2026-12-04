#include "framework/localization/abi/postlain_localization.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>

struct pfl_localizer {
  struct language {char tag[32]{};uint8_t len=0;bool rtl=false;};
  struct message {
    uint16_t language=0;char key[97]{};
    char text[PFL_MAX_TEXT_BYTES+1]{};
    uint16_t keylen=0,textlen=0;
  };
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  std::array<language,PFL_MAX_LANGUAGES> languages{};
  std::array<message,PFL_MAX_MESSAGES> messages{};
  uint32_t languages_count=1,messages_count=0,current=0;
  pfl_localizer(){std::memcpy(languages[0].tag,"en",2);languages[0].len=2;}
};
namespace {
template<typename F> plf_status with(pfl_localizer* s,F&& f) noexcept {
  if(!s)return PLF_INVALID_ARGUMENT;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  plf_status code=PLF_INTERNAL_ERROR;
  try{code=std::forward<F>(f)();}
  catch(const std::bad_alloc&){code=PLF_OUT_OF_MEMORY;}
  catch(...){code=PLF_INTERNAL_ERROR;}
  s->gate.clear(std::memory_order_release);return code;
}
bool valid_tag(plf_string_view s) noexcept {
  if(!s.data||!s.size||s.size>31)return false;
  for(size_t i=0;i<s.size;++i) {
    const unsigned char c=static_cast<unsigned char>(s.data[i]);
    if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
         (c>='0'&&c<='9')||c=='-'))return false;
  }
  return true;
}
bool valid_utf8(plf_string_view s) noexcept {
  if(s.size&&!s.data)return false;
  size_t i=0;
  while(i<s.size) {
    unsigned char c=static_cast<unsigned char>(s.data[i++]);
    if(c<0x80)continue;
    uint32_t value=0;unsigned need=0;
    if((c&0xe0u)==0xc0u){value=c&0x1fu;need=1;if(value<2)return false;}
    else if((c&0xf0u)==0xe0u){value=c&0x0fu;need=2;}
    else if((c&0xf8u)==0xf0u){value=c&7u;need=3;if(value>4)return false;}
    else return false;
    if(s.size-i<need)return false;
    for(unsigned j=0;j<need;++j) {
      const unsigned char t=static_cast<unsigned char>(s.data[i++]);
      if((t&0xc0u)!=0x80u)return false;
      value=(value<<6)|(t&0x3fu);
    }
    if(value<0x80u||(need==2&&value<0x800u)||
       (need==3&&value<0x10000u)||
       value>0x10ffffu||(value>=0xd800u&&value<=0xdfffu))return false;
  }
  return true;
}
int find_lang(const pfl_localizer* s,plf_string_view tag) noexcept {
  for(uint32_t i=0;i<s->languages_count;++i) {
    const auto& l=s->languages[i];
    if(l.len==tag.size&&!std::memcmp(l.tag,tag.data,tag.size))
      return static_cast<int>(i);
  }
  return -1;
}
plf_status create(pfl_localizer** out) noexcept {
  if(!out)return PLF_INVALID_ARGUMENT;
  *out=new(std::nothrow)pfl_localizer();
  return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfl_localizer** ptr) noexcept {
  if(!ptr||!*ptr)return PLF_INVALID_ARGUMENT;
  auto* s=*ptr;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  delete s;*ptr=nullptr;return PLF_OK;
}
plf_status add_lang(pfl_localizer* s,plf_string_view tag,uint32_t rtl) noexcept {
  return with(s,[&]() -> plf_status {
    if(!valid_tag(tag)||rtl>1)return PLF_INVALID_ARGUMENT;
    if(find_lang(s,tag)>=0)return PLF_ALREADY_EXISTS;
    if(s->languages_count>=PFL_MAX_LANGUAGES)return PLF_QUEUE_FULL;
    auto& l=s->languages[s->languages_count++];
    l.len=static_cast<uint8_t>(tag.size);l.rtl=rtl!=0;
    std::memcpy(l.tag,tag.data,tag.size);
    return PLF_OK;
  });
}
plf_status add(pfl_localizer* s,const pfl_message* m) noexcept {
  return with(s,[&]() -> plf_status {
    if(!m||m->struct_size!=sizeof(*m)||m->flags||
       !valid_tag(m->language)||!m->key.data||!m->key.size||m->key.size>96||
       m->value.size>PFL_MAX_TEXT_BYTES||!valid_utf8(m->value))
      return PLF_INVALID_ARGUMENT;
    const int lang=find_lang(s,m->language);
    if(lang<0)return PLF_NOT_FOUND;
    for(size_t i=0;i<m->key.size;++i) {
      const char c=m->key.data[i];
      if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
           (c>='0'&&c<='9')||c=='_'||c=='.'||c=='-'))return PLF_INVALID_ARGUMENT;
    }
    for(uint32_t i=0;i<s->messages_count;++i) {
      const auto& e=s->messages[i];
      if(e.language==static_cast<uint16_t>(lang)&&e.keylen==m->key.size &&
         !std::memcmp(e.key,m->key.data,m->key.size))return PLF_ALREADY_EXISTS;
    }
    if(s->messages_count>=PFL_MAX_MESSAGES)return PLF_QUEUE_FULL;
    auto& e=s->messages[s->messages_count++];
    e.language=static_cast<uint16_t>(lang);e.keylen=static_cast<uint16_t>(m->key.size);
    e.textlen=static_cast<uint16_t>(m->value.size);
    std::memcpy(e.key,m->key.data,m->key.size);
    if(m->value.size)std::memcpy(e.text,m->value.data,m->value.size);
    return PLF_OK;
  });
}
plf_status set_current(pfl_localizer* s,plf_string_view tag) noexcept {
  return with(s,[&]() -> plf_status {
    if(!valid_tag(tag))return PLF_INVALID_ARGUMENT;
    const int index=find_lang(s,tag);
    if(index<0)return PLF_NOT_FOUND;
    s->current=static_cast<uint32_t>(index);
    return PLF_OK;
  });
}
plf_status lookup(pfl_localizer* s,plf_string_view key,char* out,
                  size_t cap,size_t* required) noexcept {
  return with(s,[&]() -> plf_status {
    if(!key.data||!key.size||key.size>96||!required)return PLF_INVALID_ARGUMENT;
    const pfl_localizer::message* selected=nullptr;
    for(uint32_t i=0;i<s->messages_count;++i) {
      const auto& m=s->messages[i];
      if(m.keylen==key.size&&!std::memcmp(m.key,key.data,key.size)) {
        if(m.language==s->current){selected=&m;break;}
        if(m.language==0)selected=&m;
      }
    }
    if(!selected)return PLF_NOT_FOUND;
    *required=selected->textlen+1;
    if(cap<*required)return PLF_BUFFER_TOO_SMALL;
    if(!out)return PLF_INVALID_ARGUMENT;
    if(selected->textlen)std::memcpy(out,selected->text,selected->textlen);
    out[selected->textlen]=0;
    return PLF_OK;
  });
}
plf_status locale(pfl_localizer* s,pfl_locale_info* out) noexcept {
  return with(s,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    const auto& l=s->languages[s->current];
    *out={sizeof(*out),l.rtl?1u:0u,{l.tag,l.len}};
    return PLF_OK;
  });
}
const pfl_api_v1 table{sizeof(pfl_api_v1),PFL_ABI_MAJOR,PFL_ABI_MINOR,
                      create,destroy,add_lang,add,set_current,lookup,locale};
}
extern "C" const pfl_api_v1* pfl_get_api(uint32_t major,uint32_t minor){
  return major==PFL_ABI_MAJOR&&minor<=PFL_ABI_MINOR?&table:nullptr;
}
