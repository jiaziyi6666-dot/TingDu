package study.tingdu.reader;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Checks only when requested. Downloading and handing off to Android are separate actions. */
final class Updates {
    private static final String PROJECT="jiaziyi6666-dot/TingDu";
    private static final String BASE="https://github.com/"+PROJECT+"/releases";
    private static final String API="https://api.github.com/repos/"+PROJECT+"/releases/latest";
    private static final String APK="TingDu-Android.apk", MANIFEST="TingDu-update.json";
    private static final String[] HOSTS={"github.com","api.github.com","release-assets.githubusercontent.com",
        "objects.githubusercontent.com","github-releases.githubusercontent.com"};
    private final Core app;
    private final JSONObject cfg;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private volatile WeakReference<MainActivity> activity=new WeakReference<>(null);
    private volatile boolean running, cancelled, permissionPending, installerOpened;
    private volatile HttpsURLConnection open;
    private volatile String status="idle",message="",retry="check";
    private volatile JSONObject release;
    private volatile long received;
    private final File target;

    Updates(Core core) throws Exception {
        app=core;
        try (InputStream in=app.context.getAssets().open("site/release.json")) {
            cfg=new JSONObject(new String(Core.bytes(in,8192),Core.utf));
        }
        target=UpdateProvider.file(app.context);
        // Discard the old downloaded package after a successful installation.
        if (target.isFile()) {
            PackageInfo old=app.context.getPackageManager().getPackageArchiveInfo(target.getPath(),0);
            if (old==null || code(old)<=cfg.getInt("code")) target.delete();
        }
    }
    void attach(MainActivity a){activity=new WeakReference<>(a);}
    boolean busy(){return running;}
    private static final class Bad extends Exception {
        Bad(String s){super(s);}
    }
    private static long code(PackageInfo p) {
        return Build.VERSION.SDK_INT>=28 ? p.getLongVersionCode() : p.versionCode;
    }
    private void checkCancel() throws InterruptedIOException {
        if (cancelled) throw new InterruptedIOException();
    }
    static int compare(String x,String y) throws Bad {
        String pattern="(?:0|[1-9][0-9]{0,5})(?:\\.(?:0|[1-9][0-9]{0,5})){2}";
        if (!x.matches(pattern)||!y.matches(pattern)) throw new Bad("版本号无效。");
        String[] a=x.split("\\."),b=y.split("\\.");
        for (int j=0;j<3;j++){
            int r=Integer.compare(Integer.parseInt(a[j]),Integer.parseInt(b[j]));
            if (r!=0)return r;
        }
        return 0;
    }
    private HttpsURLConnection connect(String source,long offset,int timeout) throws Exception {
        URL url=new URL(source);
        for(int hop=0;hop<6;hop++){
            checkCancel();
            if (!"https".equals(url.getProtocol()) || !Arrays.asList(HOSTS).contains(url.getHost().toLowerCase(Locale.US))
                || url.getUserInfo()!=null || (url.getPort()!=-1 && url.getPort()!=443))
                throw new Bad("下载地址不属于受信任的 GitHub 发行服务。");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            open=c;
            c.setInstanceFollowRedirects(false); c.setUseCaches(false);
            c.setConnectTimeout(12000); c.setReadTimeout(timeout);
            c.setRequestProperty("User-Agent","TingDu-Android/"+cfg.getString("version"));
            c.setRequestProperty("Accept-Encoding","identity");
            if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            int result=c.getResponseCode();
            if(result==301||result==302||result==303||result==307||result==308){
                String dest=c.getHeaderField("Location");
                c.disconnect();if(dest==null)throw new IOException();
                url=new URL(url,dest);
            }else return c;
        }
        throw new IOException("redirect limit");
    }
    private byte[] get(String source,int max) throws Exception {
        HttpsURLConnection c=connect(source,0,14000);
        try {
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            try (InputStream in=c.getInputStream()){return Core.bytes(in,max);}
        } finally { c.disconnect(); open=null; }
    }
    private JSONObject verify(byte[] data) throws Bad {
        try{
            JSONObject wrapper=new JSONObject(new String(data,Core.utf));
            byte[] raw=Base64.decode(wrapper.getString("payload"),Base64.DEFAULT);
            byte[] sig=Base64.decode(wrapper.getString("signature"),Base64.DEFAULT);
            Signature verifier=Signature.getInstance("SHA256withRSA");
            verifier.initVerify(KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.decode(cfg.getString("key"),Base64.DEFAULT))));
            verifier.update("TingDu signed release v1\n".getBytes(StandardCharsets.US_ASCII));
            verifier.update(raw);
            if(!verifier.verify(sig))throw new GeneralSecurityException();
            JSONObject r=new JSONObject(new String(raw,Core.utf));
            if(r.getInt("schema")!=1||!app.context.getPackageName().equals(r.getString("app")))throw new GeneralSecurityException();
            JSONObject item=r.getJSONObject("assets").getJSONObject(APK);
            if(item.getLong("size")<=0||item.getLong("size")>=2147483648L
               ||!item.getString("sha256").matches("[a-f0-9]{64}")||r.getInt("code")<1)throw new GeneralSecurityException();
            r.getJSONArray("notes");
            compare(r.getString("version"),cfg.getString("version"));
            return r;
        }catch(Exception e){throw new Bad("版本清单签名或格式校验失败，已停止更新。");}
    }
    private void check() throws Exception {
        JSONObject r;
        try{r=verify(get(BASE+"/latest/download/"+MANIFEST,65536));}
        catch(IOException e){
            checkCancel();
            JSONObject v=new JSONObject(new String(get(API,1048576),Core.utf));
            if(v.getBoolean("draft")||v.getBoolean("prerelease"))throw new Bad("暂未找到稳定版。");
            String tag=v.getString("tag_name");
            if(!tag.startsWith("v"))throw new Bad("版本标签无效。");
            compare(tag.substring(1),cfg.getString("version"));
            r=verify(get(BASE+"/download/"+tag+"/"+MANIFEST,65536));
            if(!tag.equals("v"+r.getString("version")))throw new Bad("发行版标签与签名清单不匹配。");
        }
        checkCancel();
        if(compare(r.getString("version"),cfg.getString("version"))<=0){
            release=null;status="current";return;
        }
        if(r.getInt("code")<=cfg.getInt("code"))throw new Bad("新版的安卓构建号过低，无法覆盖安装。");
        release=r;
        status="available";
    }
    private JSONObject artifact() throws Exception {return release.getJSONObject("assets").getJSONObject(APK);}
    private String hash(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[131072];
        try(InputStream input=new BufferedInputStream(new FileInputStream(f))){
            int n;while((n=input.read(buf))>0){checkCancel();md.update(buf,0,n);}
        }
        return Sync.hex(md.digest());
    }
    private void validate(File f)throws Exception{
        if(f.length()!=artifact().getLong("size")||!hash(f).equals(artifact().getString("sha256")))
            throw new Bad("更新包的 SHA-256 不匹配，已停止安装。");
        PackageManager pm=app.context.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo local=pm.getPackageInfo(app.context.getPackageName(),flags);
        PackageInfo remote=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);
        if(remote==null||!local.packageName.equals(remote.packageName)||code(remote)<=code(local)||
           code(remote)!=release.getInt("code")||!release.getString("version").equals(remote.versionName))
            throw new Bad("安装包的包名或版本校验未通过。");
        android.content.pm.Signature[] from,to;
        if(Build.VERSION.SDK_INT>=28){
            from=local.signingInfo.getApkContentsSigners();to=remote.signingInfo.getApkContentsSigners();
        }else{from=local.signatures;to=remote.signatures;}
        if(from==null||from.length!=1||!Arrays.equals(from,to))
            throw new Bad("安装签名不同，无法覆盖当前应用。请保留原应用和学习记录。");
    }
    private void download()throws Exception{
        long total=artifact().getLong("size");
        if(target.isFile()&&target.length()==total&&hash(target).equals(artifact().getString("sha256"))){
            validate(target);received=total;status="ready";return;
        }
        File part=new File(app.context.getCacheDir(),artifact().getString("sha256")+".part");
        if(part.length()>total)part.delete();
        if(app.context.getCacheDir().getUsableSpace()<total-part.length()+40000000L)
            throw new Bad("手机空间不足，请腾出空间再下载。");
        String url=BASE+"/download/v"+release.getString("version")+"/"+APK;
        for(int attempt=0;attempt<3&&part.length()<total;attempt++){
            checkCancel();
            long at=part.length();received=at;
            try{
                HttpsURLConnection c=connect(url,at,35000);
                int result=c.getResponseCode();
                if(result==416&&at>0){part.delete();continue;}
                if(result==200){received=0;at=0;}
                else if(result==206){
                    String interval=c.getHeaderField("Content-Range");
                    if(interval==null||!interval.startsWith("bytes "+at+"-"))throw new Bad("服务器返回了错误的续传位置。");
                }else throw new IOException("HTTP "+result);
                try(InputStream in=c.getInputStream();OutputStream file=new BufferedOutputStream(new FileOutputStream(part,at!=0))){
                    byte[] buf=new byte[131072];int n;
                    while((n=in.read(buf))!=-1){
                        checkCancel();if(received+n>total)throw new Bad("下载大小异常。");
                        file.write(buf,0,n);received+=n;
                    }
                }
                if(received!=total)throw new IOException("interrupted");
            }catch(IOException e){
                checkCancel();if(attempt==2)throw e;Thread.sleep(1000L*(1+attempt));
            }finally{if(open!=null)open.disconnect();open=null;}
        }
        checkCancel();
        if(!part.isFile()||part.length()!=total||!hash(part).equals(artifact().getString("sha256"))){
            part.delete();throw new Bad("更新文件校验失败，请重新下载。");
        }
        Files.move(part.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        validate(target);received=total;status="ready";
    }
    private void install()throws Exception{
        if(app.busy()||app.sync.busy())throw new Bad("请先等待生成和同步任务完成。");
        validate(target);
        Activity a=activity.get();
        if(a==null||a.isFinishing())throw new Bad("请返回听读，再点安装。");
        a.runOnUiThread(()->{
            try{
                if(!a.getPackageManager().canRequestPackageInstalls()){
                    status="permission";permissionPending=true;
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));
                    return;
                }
                Intent view=new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(UpdateProvider.APK,"application/vnd.android.package-archive");
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                installerOpened=true;status="installing";a.startActivity(view);
            }catch(Exception e){
                permissionPending=false;installerOpened=false;message="系统无法打开安装界面，请使用 GitHub 发行页的 APK。";status="ready";
            }
        });
    }
    void onResume(Activity a){
        if(permissionPending){
            permissionPending=false;
            if(a.getPackageManager().canRequestPackageInstalls()){
                try{status="ready";action("install");}catch(Exception ignored){status="ready";}
            }else status="permission";
        }else if(installerOpened){installerOpened=false;status="ready";}
    }
    private void job(String action){
        try{
            if(action.equals("check"))check();
            else if(action.equals("download"))download();
            else install();
        }catch(Exception e){
            if(cancelled)status=release==null?"idle":"available";
            else{
                retry=action.equals("check")?"check":action.equals("install")&&target.isFile()?"install":"download";
                message=e instanceof Bad?e.getMessage():"连接 GitHub 失败或下载中断，请检查网络后重试。离线练习不受影响。";
                status="failed";
            }
        }finally{
            if(open!=null)open.disconnect();
            open=null;
            synchronized(this){
                if(cancelled){status=release==null?"idle":"available";message="已取消，可稍后继续。";}
                running=false;
            }
        }
    }
    synchronized JSONObject action(String op)throws Exception{
        if(op.equals("cancel")&&(status.equals("checking")||status.equals("downloading"))){
            status="cancelling";cancelled=true;
            HttpsURLConnection con=open;if(con!=null)new Thread(con::disconnect).start();
        }else if(!running&&(op.equals("check")||op.equals("download")||op.equals("install"))){
            if(op.equals("check")){status="checking";release=null;received=0;}
            else if(release==null)throw new IOException("请先检查更新。");
            else if(op.equals("download")){status="downloading";received=0;}
            else{if(!target.isFile())throw new IOException("请先重新下载更新包。");status="preparing";}
            running=true;cancelled=false;message="";
            executor.submit(()->job(op));
        }
        JSONObject obj=new JSONObject().put("platform","android").put("current",cfg.getString("version"))
            .put("status",status).put("retry",retry).put("message",message).put("received",received);
        JSONObject rel=release;
        if(rel!=null)obj.put("latest",rel.getString("version")).put("notes",rel.getJSONArray("notes"))
            .put("size",rel.getJSONObject("assets").getJSONObject(APK).getLong("size"));
        return obj;
    }
}
