using System;
using System.IO;
using System.Linq;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Threading;
using Microsoft.Web.WebView2.Wpf;
using Microsoft.Web.WebView2.Core;

namespace Postlain.Cinema {
 class Player : Window {
  string mode; string[] items; int index; bool playing, ready; double volume=.7;
  MediaElement media; WebView2 web; TextBlock status; Button play; Slider scrub; DispatcherTimer timer; bool dragging;
  [StructLayout(LayoutKind.Sequential)] struct Pad {public ushort buttons; public byte lt,rt;public short lx,ly,rx,ry;}
  [StructLayout(LayoutKind.Sequential)] struct State {public uint packet;public Pad pad;}
  [DllImport("xinput9_1_0.dll")] static extern uint XInputGetState(uint i,out State state);
  int last;
  [STAThread] static void Main(string[] args) {
   if(args.Length==1 && args[0]=="--shell-probe"){AuraShell.Run(null,true);return;}
   if(args.Length>0 && args[0]=="--shell"){AuraShell.Run(null);return;}
   if(args.Length==2 && args[0]=="--shell-fixture"){AuraShell.Run(args[1]);return;}
   if(args.Length==1&&args[0]=="--self-test"){Environment.ExitCode=0;return;}
   if(args.Length==3&&args[0]=="--index"){Environment.ExitCode=MediaIndex.Run(args[1],args[2]);return;}
   if(args.Length<3)return;
   int i; if(!int.TryParse(args[1],out i))return;
   string[] entries=args.Skip(2).ToArray();
   if(i<0||i>=entries.Length||entries.Length>250)return;
   if(args[0]=="youtube"&&entries.Any(x=>!Regex.IsMatch(x,@"^[a-zA-Z0-9_-]{11}$")))return;
   if(args[0]=="local"&&entries.Any(x=>!Path.IsPathRooted(x)))return;
   if(args[0]!="youtube"&&args[0]!="local")return;
   Application app=new Application();app.Run(new Player(args[0],entries,i));
  }
  internal Player(string m,string[] list,int start){
   mode=m;items=list;index=start;Title="POSTLAIN Cinema"; WindowStyle=WindowStyle.None;WindowState=WindowState.Maximized;Background=Brushes.Black;
   ResizeMode=ResizeMode.NoResize;Foreground=Brushes.White;FontFamily=new FontFamily("Segoe UI");FontSize=17;
   var root=new Grid();root.RowDefinitions.Add(new RowDefinition());root.RowDefinitions.Add(new RowDefinition{Height=GridLength.Auto});Content=root;
   var controls=new StackPanel{Background=new SolidColorBrush(Color.FromRgb(13,22,34)),Margin=new Thickness(0)};
   status=new TextBlock{Foreground=Brushes.White,Margin=new Thickness(20,8,20,3),Text="POSTLAIN CINEMA"};controls.Children.Add(status);
   scrub=new Slider{Minimum=0,Maximum=1,Margin=new Thickness(20,0,20,0),IsEnabled=m=="local"};
   scrub.PreviewMouseDown+=(s,e)=>dragging=true; scrub.PreviewMouseUp+=(s,e)=>{if(media!=null&&ready){media.Position=TimeSpan.FromSeconds(scrub.Value);}dragging=false;};controls.Children.Add(scrub);
   var buttons=new WrapPanel{Margin=new Thickness(14,3,14,10)};controls.Children.Add(buttons);
   Add(buttons,"Back",()=>Close());Add(buttons,"Previous",()=>Move(-1));Add(buttons,"−10s",()=>Seek(-10));play=Add(buttons,"Play / Pause",Toggle);Add(buttons,"+10s",()=>Seek(10));Add(buttons,"Next",()=>Move(1));Add(buttons,"Volume −",()=>Volume(-.1));Add(buttons,"Volume +",()=>Volume(.1));if(m=="youtube")Add(buttons,"Open on YouTube",OpenExternal);
   var help=new TextBlock{Text="A / Space: Play    B / Esc: Back    D-pad: Seek / Volume    LB / RB: Previous / Next",Foreground=Brushes.LightGray,Margin=new Thickness(20,1,20,7)};controls.Children.Add(help);
   Grid.SetRow(controls,1);root.Children.Add(controls);
   if(m=="local"){
    media=new MediaElement{LoadedBehavior=MediaState.Manual,UnloadedBehavior=MediaState.Close,Stretch=Stretch.Uniform,Volume=volume};
    media.MediaOpened+=(s,e)=>{ready=true;playing=true;status.Text=Path.GetFileName(items[index])+"  ·  "+media.NaturalVideoWidth+" × "+media.NaturalVideoHeight;};
    media.MediaFailed+=(s,e)=>{ready=false;playing=false;status.Text="Cannot play this file with installed Windows codecs.";};
    media.MediaEnded+=(s,e)=>{playing=false;if(index+1<items.Length)Move(1);};
    root.Children.Add(media);Loaded+=(s,e)=>LoadLocal();
   }else{
    web=new WebView2();root.Children.Add(web);Loaded+=async(s,e)=>{try{
     string profile=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"POSTLAIN","CinemaWebView");
     var env=await CoreWebView2Environment.CreateAsync(null,profile);
     await web.EnsureCoreWebView2Async(env);
     web.CoreWebView2.Settings.AreDevToolsEnabled=false;
     web.CoreWebView2.Settings.AreDefaultContextMenusEnabled=false;
     web.CoreWebView2.SetVirtualHostNameToFolderMapping("player.postlain.local",Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"web"),CoreWebView2HostResourceAccessKind.DenyCors);
     web.CoreWebView2.NavigationStarting+=(o,n)=>{Uri uri;if(!Uri.TryCreate(n.Uri,UriKind.Absolute,out uri)||uri.Host!="player.postlain.local")n.Cancel=true;};
     web.CoreWebView2.NewWindowRequested+=(o,n)=>{n.Handled=true;};
     web.CoreWebView2.WebMessageReceived+=(o,n)=>{if(!n.Source.StartsWith("https://player.postlain.local/"))return;string message=n.TryGetWebMessageAsString();if(message=="ready"){ready=true;status.Text="YouTube · POSTLAIN Cinema";}else if(message.StartsWith("error:")){ready=false;status.Text="YouTube playback unavailable ("+message.Substring(6)+"). Use Open on YouTube."; }else if(message=="playing"){playing=true;}else if(message=="paused"){playing=false;}else if(message=="ended"&&index+1<items.Length)Move(1);};
     LoadYoutube();
    }catch(Exception){status.Text="WebView2 runtime unavailable. Use Open on YouTube."; }};
   }
   PreviewKeyDown+=(s,e)=>{switch(e.Key){case Key.Escape:Close();break;case Key.Space:if(mode=="youtube"&&web!=null&&web.IsKeyboardFocusWithin)return;Toggle();break;case Key.Left:if(mode=="youtube"&&web!=null&&web.IsKeyboardFocusWithin)return;Seek(-10);break;case Key.Right:if(mode=="youtube"&&web!=null&&web.IsKeyboardFocusWithin)return;Seek(10);break;case Key.Up:if(mode=="youtube"&&web!=null&&web.IsKeyboardFocusWithin)return;Volume(.1);break;case Key.Down:if(mode=="youtube"&&web!=null&&web.IsKeyboardFocusWithin)return;Volume(-.1);break;case Key.PageUp:Move(-1);break;case Key.PageDown:Move(1);break;default:return;}e.Handled=true;};
   timer=new DispatcherTimer{Interval=TimeSpan.FromMilliseconds(90)};timer.Tick+=(s,e)=>Tick();timer.Start();
   Closed+=(s,e)=>{timer.Stop();if(media!=null)media.Close();if(web!=null)web.Dispose();};
  }
  Button Add(Panel panel,string title,Action action){var b=new Button{Content=title,Margin=new Thickness(5),Padding=new Thickness(18,9,18,9),Background=new SolidColorBrush(Color.FromRgb(31,51,74)),Foreground=Brushes.White,BorderBrush=Brushes.SlateGray};b.Click+=(s,e)=>action();panel.Children.Add(b);return b;}
  void LoadLocal(){ready=false;playing=false;try{if(!File.Exists(items[index]))throw new IOException();media.Stop();media.Source=new Uri(items[index]);media.Play();status.Text=Path.GetFileName(items[index]);}catch(Exception){status.Text="File unavailable.";}}
  void LoadYoutube(){ready=false;playing=false;status.Text="Loading YouTube…";web.Source=new Uri("https://player.postlain.local/player.html?v="+items[index]);}
  void Move(int step){int next=index+step;if(next<0||next>=items.Length)return;index=next;if(media!=null)LoadLocal();else if(web!=null&&web.CoreWebView2!=null)LoadYoutube();}
  void Script(string call){if(ready&&web!=null&&web.CoreWebView2!=null){var ignored=web.ExecuteScriptAsync(call);}}
  void Toggle(){if(!ready)return;if(media!=null){if(playing)media.Pause();else media.Play();playing=!playing;}else Script("postlainToggle()");}
  void Seek(int seconds){if(!ready)return;if(media!=null){double max=media.NaturalDuration.HasTimeSpan?media.NaturalDuration.TimeSpan.TotalSeconds:double.MaxValue;media.Position=TimeSpan.FromSeconds(Math.Max(0,Math.Min(max,media.Position.TotalSeconds+seconds)));}else Script("postlainSeek("+seconds+")");}
  void Volume(double delta){volume=Math.Max(0,Math.Min(1,volume+delta));if(media!=null)media.Volume=volume;else Script("postlainVolume("+(int)(delta*100)+")");}
  void OpenExternal(){try{Process.Start(new ProcessStartInfo("https://www.youtube.com/watch?v="+items[index]){UseShellExecute=true});}catch(Exception){status.Text="Could not open YouTube.";}}
  void Tick(){
   if(media!=null&&ready&&media.NaturalDuration.HasTimeSpan&&!dragging){scrub.Maximum=Math.Max(1,media.NaturalDuration.TimeSpan.TotalSeconds);scrub.Value=Math.Min(scrub.Maximum,media.Position.TotalSeconds);}
   if(!IsActive){last=0;return;}State s;int b=0;for(uint i=0;i<4;i++){if(XInputGetState(i,out s)!=0)continue;b=s.pad.buttons;if(s.pad.lt>120)b|=0x10000;if(s.pad.rt>120)b|=0x20000;if(s.pad.lx>18000)b|=8;if(s.pad.lx< -18000)b|=4;if(s.pad.ly>18000)b|=1;if(s.pad.ly< -18000)b|=2;break;}
   int pressed=b&~last;last=b;if((pressed&0x2000)!=0){Close();return;}if((pressed&0x1000)!=0)Toggle();if((pressed&0x0100)!=0)Move(-1);if((pressed&0x0200)!=0)Move(1);if((pressed&(4|0x10000))!=0)Seek(-10);if((pressed&(8|0x20000))!=0)Seek(10);if((pressed&1)!=0)Volume(.1);if((pressed&2)!=0)Volume(-.1);
  }
 }
}
