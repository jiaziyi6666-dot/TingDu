using System;
using System.Drawing;
using System.Diagnostics;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.IO;
using System.Windows.Forms;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace ReadAlong {
 static class Launch {
  public static string Root=AppDomain.CurrentDomain.BaseDirectory;
  public static string Engine=Path.Combine(Root,"appdata");
  public static bool Self;
  public static string Info="";
  [DllImport("kernel32.dll",CharSet=CharSet.Unicode)]static extern bool SetDllDirectory(string path);
  [DllImport("user32.dll")]static extern bool SetProcessDPIAware();
  [STAThread] static void Main(string[] args) {
   Self=args.Length>0&&args[0]=="--check"; Info=Self&&args.Length>1?Path.GetFullPath(args[1]):Path.Combine(Root,"启动日志.txt");
   AppDomain.CurrentDomain.AssemblyResolve+=(s,e)=>{
      string name=new AssemblyName(e.Name).Name;
      if(!name.StartsWith("Microsoft.Web.WebView2."))return null;
      string file=Path.Combine(Engine,name+".dll");return File.Exists(file)?Assembly.LoadFrom(file):null;
   };
   SetDllDirectory(Engine);SetProcessDPIAware();
   bool first;
   using(Mutex gate=new Mutex(true,"Local\\ListenReadAlongPC_AEB215"+(Self?"Test":""),out first)){
    if(!first){MessageBox.Show("听读已经在运行，请从任务栏切换到它。","听读");return;}
    Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
    try{Run();}catch(Exception e){Fail(e);}
   }
  }
  static void Run(){Application.Run(new MainForm());}
  public static void Fail(Exception e){
   try{File.WriteAllText(Info,e.ToString(),Encoding.UTF8);}catch{}
   if(!Self)MessageBox.Show("请将整个软件目录完整解压到可以写入的位置，再启动。若系统缺少 Edge WebView2，可试用同目录里的“浏览器模式”。\n\n"+e.Message,"听读");
  }
 }
 class MainForm:Form {
  WebView2 web;
  [DllImport("dwmapi.dll")]
  static extern int DwmSetWindowAttribute(IntPtr handle,int attribute,ref int value,int size);
  void ApplyTheme(bool dark){
   BackColor=dark?Color.FromArgb(25,25,25):Color.White;
   label.ForeColor=dark?Color.FromArgb(237,237,237):Color.FromArgb(37,37,37);
   if(web!=null)web.DefaultBackgroundColor=BackColor;
   if(!IsHandleCreated||Environment.OSVersion.Platform!=PlatformID.Win32NT)return;
   try{
    int mode=dark?1:0;
    DwmSetWindowAttribute(Handle,20,ref mode,sizeof(int));
   }catch(DllNotFoundException){}catch(EntryPointNotFoundException){}
  }
  Process proc;
  bool allowClose=false;
  bool closing=false;
  bool inited=false;
  string fileRoot, address;
  Label label=new Label();
  public MainForm(){
   Text="听读  ·  英语连读 1000 句";
   Size=new Size(Math.Min(1360,Screen.PrimaryScreen.WorkingArea.Width),Math.Min(940,Screen.PrimaryScreen.WorkingArea.Height));
   MinimumSize=new Size(460,600);
   StartPosition=FormStartPosition.CenterScreen;
   ApplyTheme(true);HandleCreated+=(o,a)=>ApplyTheme(true);
   Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
   label.Text="正在打开听读…";label.Dock=DockStyle.Fill;label.TextAlign=ContentAlignment.MiddleCenter;
   label.Font=new Font("Microsoft YaHei UI",14);
   Controls.Add(label);
   if(Launch.Self){ShowInTaskbar=false;Opacity=0.0;WindowState=FormWindowState.Minimized;}
   Shown+=Startup;FormClosing+=OnQuit;FormClosed+=(s,e)=>Stop();
  }
  async void Startup(object s,EventArgs e){
   try{
    fileRoot=Environment.GetEnvironmentVariable("FLOW_DATA");
    if(String.IsNullOrEmpty(fileRoot))fileRoot=Path.Combine(Launch.Root,"我的练习");
    Directory.CreateDirectory(fileRoot);
    var psi=new ProcessStartInfo(Path.Combine(Launch.Engine,"runtime","python.exe"),"-X utf8 -u -B app/server.py --pipe");
    psi.WorkingDirectory=Launch.Engine;psi.EnvironmentVariables["FLOW_DATA"]=fileRoot;
    psi.EnvironmentVariables["TINGDU_PARENT_PID"]=Process.GetCurrentProcess().Id.ToString();
    psi.CreateNoWindow=true;psi.UseShellExecute=false;psi.RedirectStandardInput=true;psi.RedirectStandardOutput=true;psi.RedirectStandardError=true;
    psi.StandardOutputEncoding=Encoding.UTF8;psi.StandardErrorEncoding=Encoding.UTF8;
    proc=Process.Start(psi);
    var err=new StringBuilder();proc.ErrorDataReceived+=(o,a)=>{if(a.Data!=null&&err.Length<4096)err.AppendLine(a.Data);};proc.BeginErrorReadLine();
    address=await proc.StandardOutput.ReadLineAsync();
    if(address==null||!address.StartsWith("http://127.0.0.1:"))throw new Exception("本地程序没有成功启动。\n"+err.ToString());
    var env=await CoreWebView2Environment.CreateAsync(null,Path.Combine(fileRoot,"界面缓存"),new CoreWebView2EnvironmentOptions("--no-first-run"));
    web=new WebView2();web.DefaultBackgroundColor=BackColor;web.Dock=DockStyle.Fill;Controls.Add(web);web.BringToFront();
    await web.EnsureCoreWebView2Async(env);
    var w=web.CoreWebView2;
    w.WebMessageReceived+=(o,a)=>{
     if(!a.Source.StartsWith(address,StringComparison.Ordinal))return;
     if(a.WebMessageAsJson=="\"theme-light\"")ApplyTheme(false);
     if(a.WebMessageAsJson=="\"theme-dark\"")ApplyTheme(true);
    };
    w.Settings.AreDevToolsEnabled=false;w.Settings.IsStatusBarEnabled=false;w.Settings.AreDefaultContextMenusEnabled=true;
    w.Settings.IsZoomControlEnabled=true;
    w.NavigationStarting+=(o,a)=>{if(!a.Uri.StartsWith(address,StringComparison.Ordinal)&&a.Uri!="about:blank")a.Cancel=true;};
    w.NewWindowRequested+=(o,a)=>a.Handled=true;
    w.PermissionRequested+=(o,a)=>{a.State=CoreWebView2PermissionState.Deny;};
    w.DownloadStarting+=async (o,a)=>{
       if(!a.DownloadOperation.Uri.StartsWith(address,StringComparison.Ordinal)){a.Cancel=true;return;}
       using(var def=a.GetDeferral()){
        await Task.Yield();
        using(SaveFileDialog dlg=new SaveFileDialog()){
        dlg.Title="保存到本机";dlg.FileName=Path.GetFileName(a.ResultFilePath);dlg.OverwritePrompt=true;
        if(dlg.ShowDialog(this)!=DialogResult.OK){a.Cancel=true;return;}
        a.ResultFilePath=dlg.FileName;
        }
       }
    };
    w.Navigate(address);inited=true;
    WatchInstaller();
    if(Launch.Self){
     await Task.Delay(3800);
     var answer=await w.ExecuteScriptAsync("JSON.stringify([document.getElementById('main').hidden, course.rows.length,document.getElementById('english').textContent,platform])");
     File.WriteAllText(Launch.Info,answer,Encoding.UTF8);allowClose=true;Close();
    }
   }catch(Exception ex){Launch.Fail(ex);allowClose=true;Close();}
  }
  async void WatchInstaller(){
   try{
    while(!IsDisposed&&proc!=null){
     string line=await proc.StandardOutput.ReadLineAsync();
     if(line==null)return;
     if(line=="TINGDU_UPDATE_EXIT"){allowClose=true;Close();return;}
    }
   }catch(ObjectDisposedException){}catch(IOException){}catch(InvalidOperationException){}
  }
  async void OnQuit(object s,FormClosingEventArgs e){
   if(allowClose||!inited)return;
   e.Cancel=true;if(closing)return;closing=true;
   try{
    string active=await web.CoreWebView2.ExecuteScriptAsync("records.some(inProgress)");
    if(active=="true"&&MessageBox.Show("还有朗读正在生成。现在退出会中断未完成的部分，以后可以在“我的作品”继续。确定退出吗？","听读",MessageBoxButtons.YesNo,MessageBoxIcon.Question)!=DialogResult.Yes){closing=false;return;}
    await web.CoreWebView2.ExecuteScriptAsync("savePosition(); flushDraft();");
    await Task.Delay(350);
   }catch{}
   allowClose=true;Close();
  }
  void Stop(){
   try{if(web!=null)web.Dispose();}catch{}
   try{if(proc!=null&&!proc.HasExited){proc.StandardInput.WriteLine("stop");proc.StandardInput.Flush();proc.WaitForExit(4800);}if(proc!=null)proc.Dispose();}catch{}
  }
 }
}
