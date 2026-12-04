#include "framework/data/abi/postlain_data.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cstring>
#include <memory>
#include <new>
#include <utility>

struct pfd_store {
  struct record {
    char key[PFD_MAX_KEY+1]{};
    uint32_t key_size=0,size=0;
    std::unique_ptr<uint8_t[]> value;
  };
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  std::array<record,PFD_MAX_KEYS> entries{};
  pfd_config config{};
  char name[65]{};
  uint64_t revision=0;
  uint32_t count=0;
  bool dirty=false;
};
namespace {
constexpr uint32_t magic=0x50464431u;
template<typename F> plf_status with(pfd_store* s,F&& cb) noexcept {
  if(!s)return PLF_INVALID_ARGUMENT;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  plf_status result=PLF_INTERNAL_ERROR;
  try{result=std::forward<F>(cb)();}
  catch(const std::bad_alloc&){result=PLF_OUT_OF_MEMORY;}
  catch(...){result=PLF_INTERNAL_ERROR;}
  s->gate.clear(std::memory_order_release);
  return result;
}
bool name_ok(plf_string_view k,size_t max) noexcept {
  if(!k.data||!k.size||k.size>max)return false;
  for(size_t i=0;i<k.size;++i) {
    const unsigned char c=static_cast<unsigned char>(k.data[i]);
    if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
         (c>='0'&&c<='9')||c=='_'||c=='-'||c=='.'))return false;
  }
  return true;
}
pfd_store::record* find(pfd_store* s,plf_string_view k) noexcept {
  for(auto& entry:s->entries)if(entry.key_size==k.size &&
     entry.key_size && !std::memcmp(entry.key,k.data,k.size))return &entry;
  return nullptr;
}
void write32(uint8_t*& p,uint32_t x) noexcept {
  for(unsigned i=0;i<4;++i){*p++=static_cast<uint8_t>(x);x>>=8;}
}
void write64(uint8_t*& p,uint64_t x) noexcept {
  for(unsigned i=0;i<8;++i){*p++=static_cast<uint8_t>(x);x>>=8;}
}
bool read32(const uint8_t*& p,const uint8_t* end,uint32_t& out) noexcept {
  if(static_cast<size_t>(end-p)<4)return false;
  out=0;
  for(unsigned i=0;i<4;++i)out|=uint32_t(*p++)<<(i*8);
  return true;
}
bool read64(const uint8_t*& p,const uint8_t* end,uint64_t& out) noexcept {
  if(static_cast<size_t>(end-p)<8)return false;
  out=0;
  for(unsigned i=0;i<8;++i)out|=uint64_t(*p++)<<(i*8);
  return true;
}
uint32_t checksum(const uint8_t* p,size_t n) noexcept {
  uint32_t v=2166136261u;
  for(size_t i=0;i<n;++i){v^=p[i];v*=16777619u;}
  return v;
}
plf_status create(const pfd_config* conf,pfd_store** out) noexcept {
  if(!out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if(!conf||conf->struct_size!=sizeof(*conf)||conf->reserved||
      conf->io.struct_size!=sizeof(pfd_io)||conf->io.flags||
      !conf->io.read||!conf->io.atomic_replace||
      !name_ok(conf->namespace_id,64)||!conf->schema_major)
    return PLF_INVALID_ARGUMENT;
  auto* s=new(std::nothrow)pfd_store();
  if(!s)return PLF_OUT_OF_MEMORY;
  s->config=*conf;
  std::memcpy(s->name,conf->namespace_id.data,conf->namespace_id.size);
  s->config.namespace_id={s->name,conf->namespace_id.size};
  *out=s;
  return PLF_OK;
}
plf_status destroy(pfd_store** ptr) noexcept {
  if(!ptr||!*ptr)return PLF_INVALID_ARGUMENT;
  auto* s=*ptr;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  if(s->dirty){s->gate.clear(std::memory_order_release);return PLF_INVALID_STATE;}
  delete s;*ptr=nullptr;return PLF_OK;
}
plf_status put(pfd_store* s,plf_string_view key,const uint8_t* value,size_t bytes) noexcept {
  return with(s,[&]() -> plf_status {
    if(!name_ok(key,PFD_MAX_KEY)||bytes>PFD_MAX_VALUE||(bytes&&!value))return PLF_INVALID_ARGUMENT;
    auto* e=find(s,key);
    if(!e && s->count==PFD_MAX_KEYS)return PLF_QUEUE_FULL;
    if(s->revision==UINT64_MAX)return PLF_INVALID_STATE;
    std::unique_ptr<uint8_t[]> copy;
    if(bytes) {
      copy.reset(new(std::nothrow)uint8_t[bytes]);
      if(!copy)return PLF_OUT_OF_MEMORY;
      std::memcpy(copy.get(),value,bytes);
    }
    if(!e) {
      for(auto& candidate:s->entries)if(!candidate.key_size){e=&candidate;break;}
      if(!e)return PLF_INTERNAL_ERROR;
      std::memcpy(e->key,key.data,key.size);
      e->key[key.size]=0;
      e->key_size=static_cast<uint32_t>(key.size);
      ++s->count;
    }
    e->value=std::move(copy);
    e->size=static_cast<uint32_t>(bytes);
    ++s->revision;s->dirty=true;
    return PLF_OK;
  });
}
plf_status erase(pfd_store* s,plf_string_view key) noexcept {
  return with(s,[&]() -> plf_status {
    if(!name_ok(key,PFD_MAX_KEY))return PLF_INVALID_ARGUMENT;
    auto* e=find(s,key);
    if(!e)return PLF_NOT_FOUND;
    if(s->revision==UINT64_MAX)return PLF_INVALID_STATE;
    *e=pfd_store::record{};
    --s->count;++s->revision;s->dirty=true;
    return PLF_OK;
  });
}
plf_status get(pfd_store* s,plf_string_view key,uint8_t* dst,size_t cap,size_t* required) noexcept {
  return with(s,[&]() -> plf_status {
    if(!name_ok(key,PFD_MAX_KEY)||!required)return PLF_INVALID_ARGUMENT;
    const auto* e=find(s,key);
    if(!e)return PLF_NOT_FOUND;
    *required=e->size;
    if(cap<e->size)return PLF_BUFFER_TOO_SMALL;
    if(e->size&&!dst)return PLF_INVALID_ARGUMENT;
    if(e->size)std::memcpy(dst,e->value.get(),e->size);
    return PLF_OK;
  });
}
plf_status commit(pfd_store* s) noexcept {
  return with(s,[&]() -> plf_status {
    if(!s->dirty)return PLF_OK;
    size_t bytes=4+4+4+8+4+4+1+s->config.namespace_id.size;
    for(const auto& e:s->entries)if(e.key_size)bytes+=8+e.key_size+e.size;
    if(bytes>PFD_MAX_BLOB)return PLF_OUT_OF_MEMORY;
    auto buf=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[bytes]);
    if(!buf)return PLF_OUT_OF_MEMORY;
    uint8_t* p=buf.get();
    write32(p,magic);write32(p,s->config.schema_major);
    write32(p,s->config.schema_minor);write64(p,s->revision);
    write32(p,s->count);uint8_t* crc=p;write32(p,0);
    *p++=static_cast<uint8_t>(s->config.namespace_id.size);
    std::memcpy(p,s->config.namespace_id.data,s->config.namespace_id.size);
    p+=s->config.namespace_id.size;
    for(const auto& e:s->entries)if(e.key_size) {
      write32(p,e.key_size);write32(p,e.size);
      std::memcpy(p,e.key,e.key_size);p+=e.key_size;
      if(e.size){std::memcpy(p,e.value.get(),e.size);p+=e.size;}
    }
    /* Hash bytes excluding the stored checksum field. */
    const uint32_t h=checksum(crc+4,static_cast<size_t>(p-(crc+4)));
    for(unsigned i=0;i<4;++i)crc[i]=static_cast<uint8_t>(h>>(i*8));
    const auto result=s->config.io.atomic_replace(s->config.io.user,buf.get(),bytes);
    if(result==PLF_OK)s->dirty=false;
    return result;
  });
}
plf_status load(pfd_store* s) noexcept {
  return with(s,[&]() -> plf_status {
    if(s->dirty)return PLF_INVALID_STATE;
    auto bytes=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[PFD_MAX_BLOB]);
    if(!bytes)return PLF_OUT_OF_MEMORY;
    size_t received=0;
    auto status=s->config.io.read(s->config.io.user,bytes.get(),PFD_MAX_BLOB,&received);
    if(status!=PLF_OK)return status;
    if(received<29||received>PFD_MAX_BLOB)return PLF_INCOMPATIBLE_SCHEMA;
    const uint8_t* p=bytes.get(),*end=p+received;
    uint32_t m=0,major=0,minor=0,count=0,crc=0;
    uint64_t revision=0;
    if(!read32(p,end,m)||!read32(p,end,major)||!read32(p,end,minor)||
       !read64(p,end,revision)||!read32(p,end,count)||!read32(p,end,crc))
      return PLF_INCOMPATIBLE_SCHEMA;
    if(m!=magic||major!=s->config.schema_major||minor>s->config.schema_minor||
       !revision||count>PFD_MAX_KEYS||p>=end)return PLF_INCOMPATIBLE_SCHEMA;
    const auto length=*p++;
    if(length!=s->config.namespace_id.size||static_cast<size_t>(end-p)<length||
       std::memcmp(p,s->config.namespace_id.data,length))
      return PLF_INCOMPATIBLE_SCHEMA;
    p+=length;
    if(checksum(bytes.get()+28,received-28)!=crc)return PLF_INCOMPATIBLE_SCHEMA;
    auto temp=std::unique_ptr<pfd_store::record[]>(new(std::nothrow)pfd_store::record[PFD_MAX_KEYS]);
    if(!temp)return PLF_OUT_OF_MEMORY;
    for(uint32_t i=0;i<count;++i) {
      uint32_t nk=0,nv=0;
      if(!read32(p,end,nk)||!read32(p,end,nv)||!nk||nk>PFD_MAX_KEY||
         nv>PFD_MAX_VALUE||static_cast<size_t>(end-p)<static_cast<size_t>(nk)+nv)
        return PLF_INCOMPATIBLE_SCHEMA;
      plf_string_view key{reinterpret_cast<const char*>(p),nk};
      if(!name_ok(key,PFD_MAX_KEY))return PLF_INCOMPATIBLE_SCHEMA;
      for(uint32_t j=0;j<i;++j)
        if(temp[j].key_size==nk&&!std::memcmp(temp[j].key,p,nk))
          return PLF_INCOMPATIBLE_SCHEMA;
      auto& e=temp[i];
      std::memcpy(e.key,p,nk);e.key_size=nk;p+=nk;
      e.size=nv;
      if(nv) {
        e.value.reset(new(std::nothrow)uint8_t[nv]);
        if(!e.value)return PLF_OUT_OF_MEMORY;
        std::memcpy(e.value.get(),p,nv);p+=nv;
      }
    }
    if(p!=end)return PLF_INCOMPATIBLE_SCHEMA;
    for(uint32_t i=0;i<PFD_MAX_KEYS;++i)s->entries[i]=std::move(temp[i]);
    s->count=count;s->revision=revision;s->dirty=false;
    return PLF_OK;
  });
}
plf_status walk(pfd_store* s,pfd_visit fn,void* user) noexcept {
  return with(s,[&]() -> plf_status {
    if(!fn)return PLF_INVALID_ARGUMENT;
    for(const auto& e:s->entries)if(e.key_size) {
      const pfd_record rec{sizeof(pfd_record),0,{e.key,e.key_size},
                           e.value.get(),e.size,0};
      plf_status result;
      try{result=fn(user,&rec);}catch(...){return PLF_INTERNAL_ERROR;}
      if(result!=PLF_OK)return result;
    }
    return PLF_OK;
  });
}
plf_status snapshot(pfd_store* s,pfd_snapshot* out) noexcept {
  return with(s,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    *out={sizeof(*out),s->count,s->config.schema_major,s->config.schema_minor,
          s->revision,s->dirty?1u:0u,0};
    return PLF_OK;
  });
}
plf_status migrate(pfd_store* s,pfd_migration fn,void* user) noexcept {
  return with(s,[&]() -> plf_status {
    if(!fn||s->dirty)return PLF_INVALID_ARGUMENT;
    auto bytes=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[PFD_MAX_BLOB]);
    if(!bytes)return PLF_OUT_OF_MEMORY;
    size_t received=0;
    auto result=s->config.io.read(s->config.io.user,bytes.get(),PFD_MAX_BLOB,&received);
    if(result!=PLF_OK)return result;
    if(received<29||received>PFD_MAX_BLOB)return PLF_INCOMPATIBLE_SCHEMA;
    const uint8_t* p=bytes.get(),*end=p+received;
    uint32_t magic_read=0,old_major=0,old_minor=0;
    if(!read32(p,end,magic_read)||!read32(p,end,old_major)||
       !read32(p,end,old_minor)||magic_read!=magic)
       return PLF_INCOMPATIBLE_SCHEMA;
    if(old_major==s->config.schema_major &&
       old_minor==s->config.schema_minor)return PLF_OK;
    /* Hook must atomically rewrite the target versioned snapshot.
     * No actual commit before a host-authorized validated destination. */
    try{result=fn(user,old_major,old_minor,bytes.get(),&received,PFD_MAX_BLOB);}
    catch(...){return PLF_INTERNAL_ERROR;}
    if(result!=PLF_OK)return result;
    if(received<29||received>PFD_MAX_BLOB)return PLF_INCOMPATIBLE_SCHEMA;
    const uint8_t* cur=bytes.get(),*finish=bytes.get()+received;
    uint32_t m=0,major=0,minor=0,count=0,crc=0;
    uint64_t revision=0;
    if(!read32(cur,finish,m)||!read32(cur,finish,major)||
       !read32(cur,finish,minor)||!read64(cur,finish,revision)||
       !read32(cur,finish,count)||!read32(cur,finish,crc)||
       m!=magic||major!=s->config.schema_major||
       minor!=s->config.schema_minor||!revision||
       count>PFD_MAX_KEYS||cur>=finish)return PLF_INCOMPATIBLE_SCHEMA;
    const uint8_t n=*cur++;
    if(n!=s->config.namespace_id.size ||
       static_cast<size_t>(finish-cur)<n ||
       std::memcmp(cur,s->config.namespace_id.data,n)||
       checksum(bytes.get()+28,received-28)!=crc)
       return PLF_INCOMPATIBLE_SCHEMA;
    cur+=n;
    for(uint32_t i=0;i<count;++i) {
      uint32_t key_len=0,value_len=0;
      if(!read32(cur,finish,key_len)||!read32(cur,finish,value_len)||
         key_len==0||key_len>PFD_MAX_KEY||value_len>PFD_MAX_VALUE||
         static_cast<size_t>(finish-cur)<static_cast<size_t>(key_len)+value_len)
         return PLF_INCOMPATIBLE_SCHEMA;
      plf_string_view key{reinterpret_cast<const char*>(cur),key_len};
      if(!name_ok(key,PFD_MAX_KEY))return PLF_INCOMPATIBLE_SCHEMA;
      cur+=key_len+value_len;
    }
    if(cur!=finish)return PLF_INCOMPATIBLE_SCHEMA;
    return s->config.io.atomic_replace(s->config.io.user,bytes.get(),received);
  });
}
const pfd_api_v1 api{sizeof(pfd_api_v1),PFD_ABI_MAJOR,PFD_ABI_MINOR,
                     create,destroy,load,put,erase,get,commit,walk,snapshot,migrate};
}
extern "C" const pfd_api_v1* pfd_get_api(uint32_t major,uint32_t minor) {
  return major==PFD_ABI_MAJOR&&minor<=PFD_ABI_MINOR?&api:nullptr;
}
