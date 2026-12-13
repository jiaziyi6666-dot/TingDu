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
 static volatile Core app;
 ValueCallback<Uri[]> filePicker;
 String savePath;
 String base;
 protected void onCreate(Bundle saved){
  super.onCreate(saved);
  try{
   if(app==null)app=new Core(getApplicationContext());
   web=new WebView(this);
   getWindow().setStatusBarColor(Color.WHITE);
   getWindow().setNavigationBarColor(Color.WHITE);
   getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
   if(Build.VERSION.SDK_INT>=35){
    web.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(in.left,in.top,in.right,in.bottom);return i;});
   }
   setContentView(web);
   base=app.base;
   app.updates.attach(this);
   WebSettings prefs=web.getSettings();
   prefs.setJavaScriptEnabled(true);prefs.setAllowFileAccess(false);prefs.setAllowContentAccess(false);
   prefs.setDomStorageEnabled(true);prefs.setMediaPlaybackRequiresUserGesture(false);
   prefs.setCacheMode(WebSettings.LOAD_NO_CACHE);prefs.setTextZoom(100);
   web.setWebViewClient(new WebViewClient(){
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
   web.postDelayed(new Runnable(){public void run(){if(web!=null){web.setKeepScreenOn(app.busy()||app.sync.busy()||app.updates.busy());web.postDelayed(this,1800);}}},1200);
  }catch(Exception e){TextView tv=new TextView(this);tv.setText("打开失败，请检查可用空间，重启应用后再试。"+e.getMessage());tv.setPadding(32,60,32,32);setContentView(tv);}
 }
 public class Saver {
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
   else super.onBackPressed();
 }
 @Override protected void onResume(){
   super.onResume();if(app!=null)app.updates.onResume(this);
 }
 @Override protected void onDestroy(){if(web!=null){web.removeJavascriptInterface("FlowHost");web.destroy();web=null;}super.onDestroy();}
}
