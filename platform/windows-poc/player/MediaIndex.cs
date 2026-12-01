using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Media.Imaging;
using System.Globalization;

namespace Postlain.Cinema {
 static class MediaIndex {
  [StructLayout(LayoutKind.Sequential)] struct Size {public int cx,cy;}
  [ComImport,Guid("bcc18b79-ba16-442f-80c4-8a59c30c463b"),InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IShellItemImageFactory { [PreserveSig] int GetImage(Size size,int flags,out IntPtr bitmap); }
  [DllImport("shell32.dll",CharSet=CharSet.Unicode,PreserveSig=true)] static extern int SHCreateItemFromParsingName(string path,IntPtr bind,ref Guid iid,[MarshalAs(UnmanagedType.Interface)]out IShellItemImageFactory factory);
  [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr bitmap);
  public static int Run(string input,string output) {
   try {
    if(!Path.IsPathRooted(input)||!File.Exists(input)||!Path.IsPathRooted(output))return 2;
    Guid iid=typeof(IShellItemImageFactory).GUID;IShellItemImageFactory factory;
    if(SHCreateItemFromParsingName(input,IntPtr.Zero,ref iid,out factory)==0){
     IntPtr bitmap=IntPtr.Zero;
     try{if(factory.GetImage(new Size{cx=480,cy=270},8,out bitmap)==0 && bitmap!=IntPtr.Zero){
      BitmapSource source=Imaging.CreateBitmapSourceFromHBitmap(bitmap,IntPtr.Zero,Int32Rect.Empty,BitmapSizeOptions.FromEmptyOptions());
      var encoder=new PngBitmapEncoder();encoder.Frames.Add(BitmapFrame.Create(source));using(var stream=File.Create(output+".png"))encoder.Save(stream);
     }}finally{if(bitmap!=IntPtr.Zero)DeleteObject(bitmap);Marshal.ReleaseComObject(factory);}
    }
    // Shell property names are language-independent.
    Type shellType=Type.GetTypeFromProgID("Shell.Application");
    if(shellType!=null){
     dynamic shell=Activator.CreateInstance(shellType);dynamic folder=shell.NameSpace(Path.GetDirectoryName(input));dynamic item=folder==null?null:folder.ParseName(Path.GetFileName(input));
     if(item!=null){
      object duration=item.ExtendedProperty("System.Media.Duration"),width=item.ExtendedProperty("System.Video.FrameWidth"),height=item.ExtendedProperty("System.Video.FrameHeight");
      long ticks=ToLong(duration),w=ToLong(width),h=ToLong(height);
      File.WriteAllText(output+".txt",ticks.ToString(CultureInfo.InvariantCulture)+"\n"+w+"\n"+h);
     }
    }
    return 0;
   }catch{return 1;}
  }
  static long ToLong(object obj){try{return Convert.ToInt64(obj,CultureInfo.InvariantCulture);}catch{return 0;}}
 }
}
