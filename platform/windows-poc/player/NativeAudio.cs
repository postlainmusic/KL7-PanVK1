using System;
using System.Runtime.InteropServices;
namespace Postlain.Cinema {
 internal static class NativeAudio {
 [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class Enumerator {}
 [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
 interface IDeviceEnumerator {
  int EnumAudioEndpoints(int flow,int mask,out IntPtr devices);
  [PreserveSig] int GetDefaultAudioEndpoint(int flow,int role,out IDevice device);
 }
 [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"),InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
 interface IDevice {
  [PreserveSig] int Activate(ref Guid iid,int context,IntPtr parameters,[MarshalAs(UnmanagedType.IUnknown)]out object endpoint);
 }
 [ComImport,Guid("5CDF2C82-841E-4546-9722-0CF74078229A"),InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
 interface IVolume {
  [PreserveSig] int RegisterControlChangeNotify(IntPtr callback);
  [PreserveSig] int UnregisterControlChangeNotify(IntPtr callback);
  [PreserveSig] int GetChannelCount(out uint count);
  [PreserveSig] int SetMasterVolumeLevel(float value,ref Guid context);
  [PreserveSig] int SetMasterVolumeLevelScalar(float value,ref Guid context);
  [PreserveSig] int GetMasterVolumeLevel(out float value);
  [PreserveSig] int GetMasterVolumeLevelScalar(out float value);
 }
 static T WithEndpoint<T>(Func<IVolume,T> action,T fallback) {
  object enumerator=null, endpoint=null;IDevice device=null;
  try{enumerator=new Enumerator();if(((IDeviceEnumerator)enumerator).GetDefaultAudioEndpoint(0,1,out device)<0||device==null)return fallback;
   Guid iid=typeof(IVolume).GUID;if(device.Activate(ref iid,23,IntPtr.Zero,out endpoint)<0||endpoint==null)return fallback;
   return action((IVolume)endpoint);
  }catch(Exception){return fallback;}finally{foreach(object value in new[]{endpoint,device,enumerator})if(value!=null&&Marshal.IsComObject(value))Marshal.ReleaseComObject(value);}
 }
 internal static float? Read(){return WithEndpoint<float?>(endpoint=>{float value;return endpoint.GetMasterVolumeLevelScalar(out value)>=0?(float?)value:null;},null);}
 internal static bool Set(float value){return WithEndpoint(endpoint=>{Guid context=Guid.Empty;return endpoint.SetMasterVolumeLevelScalar(Math.Max(0,Math.Min(1,value)),ref context)>=0;},false);}
 }
}
