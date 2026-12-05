#include "platform/adapters/host/postlain_host_adapter.h"
#include "platform/adapters/host/postlain_host_resources.h"
#include "framework/developer/abi/postlain_developer.h"
#include <chrono>
#include <cstdint>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <sstream>
#include <string>
#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#include <dxgi.h>
#endif
extern "C" plf_status postlain_group1_reference_consumer(void);
int main(int argc,char** argv) {
 std::string path="postlain-windows-diagnostic.json";
 for(int i=1;i<argc;++i) {
  const std::string arg=argv[i];
  if(arg=="--output" && i+1<argc) path=argv[++i];
  else if(arg=="--help") {std::cout<<"Usage: POSTLAIN-Windows-Diagnostic.exe [--output report.json]\n";return 0;}
  else return 2;
 }
 plp_device_info d{};d.struct_size=sizeof(d);
 const plf_status ds=plp_host_device_info_current(&d);
 plp_host_resource_sample m{};m.struct_size=sizeof(m);
 const plf_status ms=plp_host_sample_resources(&m);
 const auto* api=plp_get_api(PLP_ABI_MAJOR,PLP_ABI_MINOR);
 const auto* dev=pfdv_get_api(1,0);
 const plf_status smoke=postlain_group1_reference_consumer();
 volatile uint64_t result=1;
 auto t0=std::chrono::steady_clock::now();
 for(unsigned j=0;j<2500000;++j) {uint64_t x=result; x^=x<<13;x^=x>>7;x^=x<<17;result=x;}
 const double ms_cpu=std::chrono::duration<double,std::milli>(std::chrono::steady_clock::now()-t0).count();
 std::ostringstream json;
 json<<std::fixed<<std::setprecision(3);
 json<<"{\n\"schema\":\"postlain.windows_diagnostic.v1\",\n";
 json<<"\"device\":{\"status\":"<<ds<<",\"platform\":"<<d.platform<<",\"logical_cpus\":"<<d.cpu_logical_count<<",\"ram_bytes\":"<<d.physical_memory_bytes<<"},\n";
 json<<"\"resources\":{\"status\":"<<ms<<",\"known_mask\":"<<m.known_mask<<",\"available_ram_bytes\":"<<m.available_memory_bytes<<"},\n";
 json<<"\"runtime\":{\"platform_api\":"<<(api?"true":"false")<<",\"developer_api\":"<<(dev?"true":"false")<<",\"group1_reference_status\":"<<smoke<<"},\n";
 json<<"\"cpu_microbenchmark\":{\"iterations\":2500000,\"elapsed_ms\":"<<ms_cpu<<"},\n\"gpus\":[";
#ifdef _WIN32
 IDXGIFactory* factory=nullptr;
 if(SUCCEEDED(CreateDXGIFactory(__uuidof(IDXGIFactory),reinterpret_cast<void**>(&factory)))) {
  bool first=true;
  for(UINT i=0;i<32;++i) {
   IDXGIAdapter* adapter=nullptr;
   if(factory->EnumAdapters(i,&adapter)!=S_OK) break;
   DXGI_ADAPTER_DESC desc{};
   if(SUCCEEDED(adapter->GetDesc(&desc))) {
    if(!first)json<<",";first=false;
    json<<"{\"vendor_id\":"<<desc.VendorId<<",\"device_id\":"<<desc.DeviceId<<",\"dedicated_video_memory_bytes\":"<<static_cast<uint64_t>(desc.DedicatedVideoMemory)<<"}";
   }
   adapter->Release();
  }
  factory->Release();
 }
#endif
 json<<"],\n\"limitations\":[\"DXGI adapter inventory only, no GPU benchmark\",\"CPU microbenchmark is not game FPS\",\"GitHub runner hardware is not owner PC\",\"Framework smoke is not complete qualification\"]\n}\n";
 std::ofstream out(path,std::ios::binary|std::ios::trunc);
 if(!out)return 3;
 out<<json.str();out.close();
 std::cout<<"POSTLAIN diagnostic: "<<path<<"\n";
 return ds==PLF_OK && ms==PLF_OK && api && dev && smoke==PLF_OK?0:1;
}
