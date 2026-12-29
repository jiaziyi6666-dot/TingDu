package study.tingdu.reader;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 WebView web;
 FrameLayout viewport;
 boolean followsSystem(){
  return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
      ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
 }
 boolean darkTheme(){
  try{
   org.json.JSONArray pair=app.state(null).optJSONArray("prefs");
   org.json.JSONObject prefs=pair==null?null:pair.optJSONObject(1);
   String choice=prefs==null?"dark":prefs.optString("theme","dark");
   return "auto".equals(choice)?followsSystem():!"light".equals(choice);
  }catch(Exception ignored){return true;}
 }
 private void surface(boolean dark){
  if(isFinishing()||isDestroyed())return;
  int color=dark?Color.rgb(25,25,25):Color.WHITE;
  if(viewport!=null)viewport.setBackgroundColor(color);
  if(web!=null)web.setBackgroundColor(color);
  Window win=getWindow();
  if(win.peekDecorView()==null)return;
  win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
  if(Build.VERSION.SDK_INT<35){
   win.setStatusBarColor(color);win.setNavigationBarColor(color);
  }
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController bars=win.getInsetsController();
   int icons=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
   if(bars!=null)bars.setSystemBarsAppearance(dark?0:icons,icons);
  }else{
   View root=win.getDecorView();
   int icons=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
   root.setSystemUiVisibility((root.getSystemUiVisibility()&~icons)|(dark?0:icons));
  }
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration next){
  super.onConfigurationChanged(next);
  if(web!=null)web.evaluateJavascript("if(window.systemAppearanceChanged)window.systemAppearanceChanged()",null);
  else if(basic!=null)basic.refreshTheme();
 }
 BasicPlayer basic;
 static volatile Core app;
 ValueCallback<Uri[]> filePicker;
 String savePath;
 String base;
 protected void onCreate(Bundle saved){
  super.onCreate(saved);
  try{
   if(app==null)app=new Core(getApplicationContext());
   app.updates.attach(this);
   boolean dark=darkTheme();
   setTheme(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
   if(needsBasicProvider()){openBasic();return;}
   try{web=new WebView(this);}
   catch(RuntimeException|LinkageError e){openBasic();return;}
   // WebView manages its own scrollable viewport and can ignore its padding.
   // Inset its parent so that fixed HTML navigation clears the system bars.
   viewport=new FrameLayout(this);
   viewport.addView(web,new FrameLayout.LayoutParams(-1,-1));
   if(Build.VERSION.SDK_INT>=35){
    getWindow().setDecorFitsSystemWindows(false);
    viewport.setOnApplyWindowInsetsListener((v,i)->{
      android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
      v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
      return WindowInsets.CONSUMED;
    });
   }
   setContentView(viewport);surface(dark);viewport.requestApplyInsets();
   base=app.base;
   WebSettings prefs=web.getSettings();
   prefs.setJavaScriptEnabled(true);prefs.setAllowFileAccess(false);prefs.setAllowContentAccess(false);
   prefs.setDomStorageEnabled(true);prefs.setMediaPlaybackRequiresUserGesture(false);
   prefs.setCacheMode(WebSettings.LOAD_NO_CACHE);prefs.setTextZoom(100);
   web.setWebViewClient(new WebViewClient(){
     @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
       if(v==web&&!isFinishing()&&!isDestroyed())openBasic();
       return true;
     }
     @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().startsWith(base);}
     @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
        if(r.getUrl().toString().startsWith(base)||"blob".equals(r.getUrl().getScheme()))return null;
        return new WebResourceResponse("text/plain","utf-8",new ByteArrayInputStream(new byte[0]));
     }
   });
   web.setWebChromeClient(new WebChromeClient(){
     @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){
       if(filePicker!=null)filePicker.onReceiveValue(null);
       filePicker=cb;
       Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
       try{startActivityForResult(i,401);}catch(Exception e){filePicker.onReceiveValue(null);filePicker=null;}
       return true;
     }
     @Override public boolean onConsoleMessage(ConsoleMessage msg){
       if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR)android.util.Log.w("Tingdu","WebView error at "+msg.lineNumber()+" "+msg.message().substring(0,Math.min(msg.message().length(),120)));
       return true;
     }
   });
   web.addJavascriptInterface(new Saver(),"FlowHost");
   web.loadUrl(base);
   // Older providers may start but reject a web feature. Do not strand users on a blank screen.
   web.postDelayed(()->{
     if(web!=null&&!isFinishing()&&!isDestroyed())web.evaluateJavascript(
       "!!document.getElementById('main')&&!document.getElementById('main').hidden",
       ok->{if(!"true".equals(ok)&&web!=null&&!isFinishing()&&!isDestroyed())openBasic();});
   },15000);
   web.postDelayed(new Runnable(){public void run(){if(web!=null){web.setKeepScreenOn(app.busy()||app.sync.busy()||app.updates.busy());web.postDelayed(this,1800);}}},1200);
  }catch(Exception e){TextView tv=new TextView(this);tv.setText("打开失败，请检查可用空间，重启应用后再试。"+e.getMessage());tv.setPadding(32,60,32,32);setContentView(tv);}
 }
 // WebView 124.0.6367 on the Android 15 16 KB image can crash natively in
 // MemoryInfra after a successful load. Avoid initializing that provider.
 boolean needsBasicProvider(){
   if(Build.VERSION.SDK_INT!=35 || android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)!=16384)return false;
   try{
    android.content.pm.PackageInfo provider=WebView.getCurrentWebViewPackage();
    return provider==null || provider.versionName==null || provider.versionName.startsWith("124.0.6367.");
   }catch(RuntimeException | LinkageError e){return true;}
 }
 private void openBasic(){
   if(basic!=null)return;
   if(web!=null){
     WebView previous=web;web=null;
     if(previous.getParent() instanceof ViewGroup)((ViewGroup)previous.getParent()).removeView(previous);
     previous.destroy();
   }
   try{
    basic=new BasicPlayer(this,app);
    surface(basic.dark);
    getWindow().getDecorView().postDelayed(new Runnable(){public void run(){
      if(basic!=null&&!isDestroyed()){
       getWindow().getDecorView().setKeepScreenOn(app.busy()||app.sync.busy()||app.updates.busy());
       getWindow().getDecorView().postDelayed(this,1800);
      }
    }},1000);
   }catch(Exception | LinkageError err){
    TextView t=new TextView(this);t.setText("请检查可用空间，并更新或启用系统 WebView 后再试。");t.setPadding(30,80,30,30);setContentView(t);
   }
 }
 public class Saver {
   @JavascriptInterface public boolean systemDark(){return followsSystem();}
   @JavascriptInterface public void appearance(boolean dark){runOnUiThread(()->surface(dark));}
   @JavascriptInterface public void save(String path,String name){
     if(!Core.mediaName(path))return;
     runOnUiThread(()->{
       if(savePath!=null)return;
       savePath=path;
       Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(Core.mime(path));i.putExtra(Intent.EXTRA_TITLE,name);
       try{startActivityForResult(i,402);}catch(Exception er){savePath=null;tip("无法打开系统保存对话框。");}
     });
   }
 }
 void tip(String s){runOnUiThread(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());}
 @Override protected void onActivityResult(int req,int res,Intent data){
   super.onActivityResult(req,res,data);
   final Uri uri=res==RESULT_OK&&data!=null?data.getData():null;
   if(req==Updates.EXPORT_REQUEST&&app!=null){app.updates.exportTo(uri);return;}
   if(req==401&&filePicker!=null){filePicker.onReceiveValue(uri==null?null:new Uri[]{uri});filePicker=null;}
   if(req==402&&savePath!=null){
    final String p=savePath;savePath=null;
    if(uri==null)return;
    new Thread(()->{
     try(InputStream in=app.stream(p);OutputStream out=getContentResolver().openOutputStream(uri)){
      Core.transfer(in,out,Long.MAX_VALUE);tip("已保存到所选位置。");
     }catch(Exception e){tip("没有保存成功，请重试。");}
    }).start();
   }
 }
 @Override public void onBackPressed(){
   if(web!=null)web.evaluateJavascript("typeof flowBack === 'function' && flowBack()",ret->{if(!"true".equals(ret))moveTaskToBack(true);});
   else if(basic==null||!basic.back())super.onBackPressed();
 }
 @Override protected void onPause(){
   if(app!=null)app.updates.onPause(this);super.onPause();
 }
 @Override protected void onResume(){
   super.onResume();if(app!=null)app.updates.onResume(this);
 }
 @Override protected void onDestroy(){if(basic!=null){basic.destroy();basic=null;}if(web!=null){web.removeJavascriptInterface("FlowHost");web.destroy();web=null;}super.onDestroy();}
}
