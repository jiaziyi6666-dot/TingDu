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
import java.util.concurrent.*;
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
        prefs=app.context.getSharedPreferences("update-sources",0);
        loadSources();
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
    private static final String DIRECT="github", AUTO="auto";
    private final ArrayList<String> mirrors=new ArrayList<>(),extra=new ArrayList<>();
    private final Map<String,JSONObject> scores=new HashMap<>();
    private final android.content.SharedPreferences prefs;
    private final ExecutorService pool=Executors.newFixedThreadPool(8);
    private volatile boolean testing, probing, switching;
    private volatile String preferred=AUTO, current="", connecting="", checkedVia="";
    private volatile long revision, speed, lastTick;
    private volatile JSONObject measured;
    private static class Switched extends IOException {}
    private synchronized List<String> sources(){
        List<String> ids=new ArrayList<>();
        ids.add(DIRECT);ids.addAll(mirrors);ids.addAll(extra);
        return ids;
    }
    private String customHost(String name)throws Bad {
        name=name.trim().toLowerCase(Locale.ROOT).replaceFirst("^https://","").replaceFirst("/+$","");
        if(name.length()>253||!name.matches("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")
           ||Arrays.asList(HOSTS).contains(name)||mirrors.contains(name)
           ||name.matches(".*\\.(internal|local|localhost|lan|home|arpa)"))
            throw new Bad("请填写公共 HTTPS 镜像域名，不含路径、端口或凭据。");
        return name;
    }
    private void loadSources()throws Exception{
        JSONArray defaults=cfg.getJSONArray("mirrors");
        for(int i=0;i<defaults.length();i++)mirrors.add(defaults.getString(i));
        for(String name:prefs.getString("custom","").split(",")){
            try{if(extra.size()<4&&!extra.contains(name))extra.add(customHost(name));}catch(Bad ignored){}
        }
        String p=prefs.getString("source",AUTO);
        preferred=sources().contains(p)?p:AUTO;
    }
    private void saveSources(){
        prefs.edit().putString("source",preferred).putString("custom",String.join(",",extra)).apply();
    }
    private void disconnect(){
        HttpsURLConnection c=open;
        if(c!=null)new Thread(c::disconnect,"TingDu-stop-source").start();
    }
    private void choose(String id)throws Exception{
        if(!AUTO.equals(id)&&!sources().contains(id))throw new Bad("请选择已有线路。");
        if(id.equals(preferred)&&(AUTO.equals(id)||id.equals(current)))return;
        preferred=id;saveSources();
        if(AUTO.equals(id)&&measured!=null&&!testing&&status.matches("available|downloading|failed|current")){
            startTest();
        }else if(!id.equals(current)||switching)requestSwitch();
    }
    private void requestSwitch(){
        if(status.equals("downloading")&&received<release.optJSONObject("assets").optJSONObject(APK).optLong("size")){
            revision++;switching=true;message="正在切换线路，已下载的数据会保留。";
            disconnect();
        }
    }
    private void guard(long rev)throws IOException{
        if(rev<0){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            return;
        }
        checkCancel();
        if(revision!=rev)throw new Switched();
    }
    private HttpsURLConnection connect(String id,String source,long offset,long end,int timeout,long rev)throws Exception{
        boolean gh=DIRECT.equals(id);
        if(!gh&&!mirrors.contains(id)){
            for(InetAddress a:InetAddress.getAllByName(customHost(id))){
                if(a.isLoopbackAddress()||a.isAnyLocalAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||
                   a.isMulticastAddress()||(a instanceof Inet6Address&&(a.getAddress()[0]&0xfe)==0xfc))
                    throw new Bad("自定义镜像必须使用公网地址。");
            }
        }
        URL url=new URL(gh?source:"https://"+id+"/"+source);
        for(int hop=0;hop<6;hop++){
            guard(rev);
            String host=url.getHost().toLowerCase(Locale.US);
            if(!"https".equals(url.getProtocol())||!(gh?Arrays.asList(HOSTS).contains(host):host.equals(id))
                ||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443))
                throw new Bad("下载地址或重定向不在所选线路内。");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            if(rev>=0)open=c;
            boolean keep=false;
            try{
                c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                c.setConnectTimeout(Math.min(9500,timeout));c.setReadTimeout(timeout);
                c.setRequestProperty("User-Agent","TingDu-Android/"+cfg.getString("version"));
                c.setRequestProperty("Accept-Encoding","identity");
                if(offset>0||end>=0)c.setRequestProperty("Range","bytes="+offset+"-"+(end<0?"":String.valueOf(end)));
                int result=c.getResponseCode();
                guard(rev);
                if(result==301||result==302||result==303||result==307||result==308){
                    String dest=c.getHeaderField("Location");
                    if(dest==null)throw new IOException();
                    url=new URL(url,dest);
                }else{keep=true;return c;}
            }finally{if(!keep)c.disconnect();}
        }
        throw new IOException("跳转次数过多。");
    }
    private byte[] get(String id,String source,int max)throws Exception{
        HttpsURLConnection c=connect(id,source,0,-1,9000,-1);
        try{
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            try(InputStream input=c.getInputStream()){return Core.bytes(input,max);}
        }finally{c.disconnect();}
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
            if(item.has("blocks")||item.has("blockSize")||item.has("sample")){
                int unit=item.getInt("blockSize");JSONArray digests=item.getJSONArray("blocks");
                if(unit<65536||unit>8388608||digests.length()!=(item.getLong("size")+unit-1)/unit
                    ||!item.getString("sample").matches("[a-f0-9]{64}"))throw new GeneralSecurityException();
                for(int i=0;i<digests.length();i++)if(!digests.getString(i).matches("[a-f0-9]{64}"))throw new GeneralSecurityException();
            }
            r.getJSONArray("notes");
            compare(r.getString("version"),cfg.getString("version"));
            return r;
        }catch(Exception e){throw new Bad("版本清单签名或格式校验失败，已停止更新。");}
    }
    private JSONObject latest(String id)throws Exception{
        try{return verify(get(id,BASE+"/latest/download/"+MANIFEST,65536));}
        catch(IOException e){
            if(!DIRECT.equals(id))throw e;
            JSONObject v=new JSONObject(new String(get(id,API,1048576),Core.utf));
            if(v.getBoolean("draft")||v.getBoolean("prerelease"))throw new Bad("暂未找到稳定版。");
            String tag=v.getString("tag_name");
            if(!tag.startsWith("v"))throw new Bad("版本标签无效。");
            compare(tag.substring(1),cfg.getString("version"));
            JSONObject r=verify(get(id,BASE+"/download/"+tag+"/"+MANIFEST,65536));
            if(!tag.equals("v"+r.getString("version")))throw new Bad("发行版标签与签名清单不匹配。");
            return r;
        }
    }
    private static long interval(HttpsURLConnection c,long start,long total,long last)throws Exception{
        String enc=c.getContentEncoding();
        if(enc!=null&&!enc.equalsIgnoreCase("identity"))throw new Bad("该线路改变了文件编码。");
        long end=total-1;
        if(start>0||last>=0||c.getResponseCode()!=200){
            String header=c.getHeaderField("Content-Range");
            if(c.getResponseCode()!=206||header==null)throw new Bad("该线路不支持断点续传。");
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)bytes ([0-9]+)-([0-9]+)/([0-9]+)").matcher(header.trim());
            if(!m.matches())throw new Bad("续传位置无效。");
            end=Long.parseLong(m.group(2));
            if(Long.parseLong(m.group(1))!=start||Long.parseLong(m.group(3))!=total
                ||end<start||end>=total||(last>=0&&end!=last))throw new Bad("续传位置或大小不符。");
        }
        if(c.getContentLengthLong()>=0&&c.getContentLengthLong()!=end-start+1)throw new Bad("线路返回的长度有误。");
        return end+1;
    }
    private static long now(){return android.os.SystemClock.elapsedRealtime();}
    private static String assetUrl(JSONObject r)throws Exception{return BASE+"/download/v"+r.getString("version")+"/"+APK;}
    private JSONObject probe(String id,JSONObject r)throws Exception{
        JSONObject item=r.getJSONObject("assets").getJSONObject(APK);
        long total=item.getLong("size"),start=total/2,last=Math.min(total,start+65536)-1;
        long began=now();
        HttpsURLConnection c=connect(id,assetUrl(r),start,last,9000,-1);
        try{
            interval(c,start,total,last);
            try(InputStream in=c.getInputStream()){
                byte[] data=Core.bytes(in,(int)(last-start+1));
                if(data.length!=last-start+1||item.has("sample")&&
                   !Sync.hex(MessageDigest.getInstance("SHA-256").digest(data)).equals(item.getString("sample")))
                    throw new Bad("测速数据不符。");
                long ms=Math.max(1,now()-began);
                return new JSONObject().put("speed",data.length*1000L/ms).put("latency",ms).put("status","ok");
            }
        }finally{c.disconnect();}
    }
    // Each worker owns its connection. Never let a stale probe replace a newer result.
    private Map<String,JSONObject> race(List<String> ids,JSONObject r,boolean background,int grace)throws Exception{
        CompletionService<Map.Entry<String,JSONObject>> jobs=new ExecutorCompletionService<>(pool);
        List<Future<?>> tasks=new ArrayList<>();
        Map<String,JSONObject> result=new LinkedHashMap<>();
        for(String id:ids){
            tasks.add(jobs.submit(()->{
                JSONObject answer;
                try{answer=r==null?latest(id):probe(id,r);}
                catch(Exception ex){answer=new JSONObject().put("status",ex instanceof Bad?"invalid":"offline");}
                return new AbstractMap.SimpleImmutableEntry<>(id,answer);
            }));
        }
        long until=now()+(r==null?17000:15000);
        try{
            while(result.size()<ids.size()&&now()<until){
                if(!background)checkCancel();
                Future<Map.Entry<String,JSONObject>> f=jobs.poll(150,TimeUnit.MILLISECONDS);
                if(f==null)continue;
                Map.Entry<String,JSONObject> item=f.get();JSONObject data=item.getValue();
                result.put(item.getKey(),data);
                if(r==null?data.has("version"):data.has("speed")){
                    until=Math.min(until,now()+grace);
                }
            }
        }finally{for(Future<?> t:tasks)t.cancel(true);}
        return result;
    }
    private void measure(List<String> ids,JSONObject r,boolean background,int grace)throws Exception{
        Map<String,JSONObject> result=race(ids,r,background,grace);
        synchronized(this){
            for(String id:ids)scores.put(id,result.containsKey(id)?result.get(id):new JSONObject().put("status","offline"));
        }
    }
    private void check(boolean all)throws Exception{
        String selected=preferred;
        List<String> ids=all||AUTO.equals(selected)?sources():Collections.singletonList(selected);
        Map<String,JSONObject> responses=race(ids,null,false,2500);
        JSONObject r=null;
        for(Map.Entry<String,JSONObject> answer:responses.entrySet()){
            JSONObject v=answer.getValue();
            if(v.has("version")&&(r==null||compare(v.getString("version"),r.getString("version"))>0)){
                r=v;checkedVia=answer.getKey();
            }
        }
        if(r==null)throw new Bad("未取得可信的版本清单，请切换下载源后重试。");
        int diff=compare(r.getString("version"),cfg.getString("version"));
        if(diff<0)throw new Bad("线路中的清单比本机版本旧，请更换线路或稍后重试。");
        if(diff>0&&r.getInt("code")<=cfg.getInt("code"))throw new Bad("新版构建号过低。");
        checkCancel();measured=r;probing=true;
        measure(ids,r,false,all?8000:3500);
        checkCancel();probing=false;
        if(diff==0){release=null;status="current";return;}
        release=r;received=part().length();status="available";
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
    private File part()throws Exception{
        return new File(app.context.getCacheDir(),artifact().getString("sha256")+".part");
    }
    private synchronized String pick(Set<String> failed,String previous){
        if(!AUTO.equals(preferred)){
            if(!failed.contains(preferred))return preferred;
            if(previous!=null&&!failed.contains(previous))return previous;
            return null;
        }
        long best=-1;String winner=null;
        for(String s:sources()){
            long rate=scores.containsKey(s)?scores.get(s).optLong("speed"):0;
            if(!failed.contains(s)&&rate>best){best=rate;winner=s;}
        }
        return winner;
    }
    private void verifyPrefix(File f,int block,JSONArray blocks)throws Exception{
        if(!f.exists()||blocks==null)return;
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(RandomAccessFile prefix=new RandomAccessFile(f,"rw")){
            byte[] buf=new byte[65536];
            for(int i=0;i<blocks.length();i++){
                checkCancel();long start=(long)i*block;
                long n=Math.min(block,artifact().getLong("size")-start);
                if(start+n>prefix.length())break;
                while(n>0){
                    int k=(int)Math.min(n,buf.length);
                    prefix.readFully(buf,0,k);hash.update(buf,0,k);n-=k;
                }
                if(!Sync.hex(hash.digest()).equals(blocks.getString(i))){
                    prefix.setLength(start);
                    return;
                }
            }
        }
    }
    private void transfer(String src,long stamp,File file,long total,int block,JSONArray blocks)throws Exception{
        long at=file.length(),saved=at;
        HttpsURLConnection c=connect(src,assetUrl(release),at,-1,15000,stamp);
        try{
            int result=c.getResponseCode();
            if(result>=400&&result!=416)throw new IOException("HTTP "+result);
            long limit=interval(c,at,total,-1);
            synchronized(this){
                guard(stamp);current=src;connecting="";switching=false;
                message=(AUTO.equals(preferred)||preferred.equals(src))?"":"所选线路暂不可用，已回到原线路续传。";
            }
            // A single writer owns the saved prefix. An incompatible response never opens it for writing.
            try(InputStream in=new BufferedInputStream(c.getInputStream(),65536);RandomAccessFile out=new RandomAccessFile(file,"rw")){
                if(out.length()!=at)throw new Bad("暂存文件大小已变化。");
                byte[] buf=new byte[65536];
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                if(blocks!=null&&at%block!=0){
                    out.seek(at-at%block);
                    while(out.getFilePointer()<at){
                        int k=(int)Math.min(buf.length,at-out.getFilePointer());
                        out.readFully(buf,0,k);hash.update(buf,0,k);
                    }
                }
                long last=at,tick=now();
                out.seek(at);
                while(at<limit){
                    guard(stamp);
                    int max=(int)Math.min(buf.length,limit-at);
                    if(blocks!=null)max=(int)Math.min(max,block-at%block);
                    int n=in.read(buf,0,max);
                    guard(stamp);
                    if(n<=0)throw new EOFException();
                    if(blocks!=null){
                        hash.update(buf,0,n);
                        if((at+n)%block==0||at+n==total){
                            int idx=(int)(at/block);
                            if(!Sync.hex(hash.digest()).equals(blocks.getString(idx))){
                                out.setLength(Math.max(saved,(long)idx*block));
                                received=out.length();
                                throw new Bad("分块校验失败，保留已验证的数据。");
                            }
                        }
                    }
                    out.write(buf,0,n);at+=n;received=at;
                    long ms=now()-tick;
                    if(ms>=500){speed=(at-last)*1000/ms;last=at;lastTick=tick=now();}
                }
            }
        }finally{c.disconnect();open=null;}
    }
    private void download()throws Exception{
        JSONObject item=artifact();
        long total=item.getLong("size");
        if(target.isFile()&&target.length()==total&&hash(target).equals(item.getString("sha256"))){
            validate(target);received=total;status="ready";return;
        }
        File partial=part();
        if(partial.length()>total)throw new Bad("暂存文件大小异常，已停止写入。");
        int block=item.optInt("blockSize");
        JSONArray blocks=item.optJSONArray("blocks");
        verifyPrefix(partial,block,blocks);received=partial.length();
        if(app.context.getCacheDir().getUsableSpace()<total-received+40000000L)
            throw new Bad("手机空间不足，请腾出空间再下载。");
        Set<String> failed=new HashSet<>();
        String previous=null;
        long generation=revision;
        while(partial.length()<total){
            checkCancel();
            long stamp;String src;
            synchronized(this){
                stamp=revision;
                if(generation!=stamp){failed.clear();generation=stamp;}
                src=pick(failed,previous);
                if(src==null)throw new Bad("线路暂时不可用，已保留下载进度。请换源后继续下载。");
                connecting=src;speed=0;
            }
            try{
                transfer(src,stamp,partial,total,block,blocks);
                previous=src;
            }catch(Exception e){
                checkCancel();
                if(stamp!=revision){
                    if(!current.isEmpty())previous=current;
                    continue;
                }
                if(e instanceof IOException&&String.valueOf(e.getMessage()).contains("ENOSPC"))throw new Bad("手机空间不足。");
                failed.add(src);
                synchronized(this){
                    scores.put(src,new JSONObject().put("status",e instanceof Bad?"invalid":"offline"));
                    switching=true;message="线路中断，正在尝试续传。";speed=0;
                }
            }finally{
                HttpsURLConnection conn=open;if(conn!=null)conn.disconnect();open=null;
            }
        }
        checkCancel();
        if(partial.length()!=total||!hash(partial).equals(item.getString("sha256"))){
            if(blocks==null)Files.move(partial.toPath(),new File(app.context.getCacheDir(),"invalid-update").toPath(),StandardCopyOption.REPLACE_EXISTING);
            throw new Bad("完整文件校验失败，已停止安装。请换源重试。");
        }
        checkCancel();
        Files.move(partial.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        validate(target);status="ready";message="";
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
            if(action.equals("check")||action.equals("test"))check(action.equals("test"));
            else if(action.equals("download"))download();
            else install();
        }catch(Exception e){
            if(!cancelled){
                retry=action.equals("download")?"download":action.equals("install")&&target.isFile()?"install":"check";
                message=e instanceof Bad?e.getMessage():"线路中断，请更换下载源后重试。离线练习不受影响。";
                status="failed";
            }
        }finally{
            HttpsURLConnection c=open;if(c!=null)c.disconnect();open=null;
            synchronized(this){
                if(cancelled){
                    status=action.equals("download")&&release!=null?"available":"idle";
                    message=action.equals("download")?"已暂停，保留下载进度。":"已取消检查。";
                }
                if(action.equals("download")&&!status.equals("ready")&&release!=null){
                    try{received=part().length();}catch(Exception ignored){}
                }
                probing=false;switching=false;connecting="";speed=0;running=false;
            }
        }
    }
    private void startTest(){
        testing=true;JSONObject snapshot=measured;
        List<String> ids=sources();
        new Thread(()->{
            try{
                measure(ids,snapshot,true,8000);
                synchronized(this){
                    String top=pick(Collections.emptySet(),null);
                    if(AUTO.equals(preferred)&&!switching&&top!=null&&!top.equals(current)&&scores.containsKey(top)
                       &&scores.get(top).optLong("speed")>0)requestSwitch();
                }
            }catch(Exception ignored){}
            finally{testing=false;}
        },"TingDu-speed").start();
    }
    synchronized JSONObject action(String op)throws Exception{return action(op,new JSONObject());}
    synchronized JSONObject action(String op,JSONObject input)throws Exception{
        if(op.equals("source")){
            choose(input.getString("source"));
        }else if(op.equals("addSource")||op.equals("removeSource")){
            if(running||testing)throw new Bad("请在测速或下载结束后编辑线路。");
            String name=customHost(input.getString("source"));
            if(op.equals("addSource")){
                if(extra.size()>=4||sources().contains(name))throw new Bad("线路已存在或超过 4 个自定义镜像。");
                extra.add(name);
            }else if(extra.remove(name)){
                if(preferred.equals(name))preferred=AUTO;
                scores.remove(name);
            }
            saveSources();
        }else if(op.equals("cancel")&&(status.equals("checking")||status.equals("downloading"))){
            status="cancelling";cancelled=true;disconnect();
        }else if(op.equals("test")&&measured!=null&&!testing&&!status.matches("checking|preparing|cancelling|installing")){
            startTest();
        }else if(!running&&op.matches("check|test|download|install")&&(!testing||op.matches("download|install"))){
            if(op.equals("check")||op.equals("test")){
                status="checking";release=null;measured=null;received=0;scores.clear();checkedVia="";current="";
            }else if(release==null)throw new IOException("请先检查更新。");
            else if(op.equals("download")){status="downloading";received=part().length();}
            else{if(!target.isFile()||!status.matches("ready|permission|installing|failed"))throw new IOException("请先重新下载更新包。");status="preparing";}
            running=true;cancelled=false;message="";
            executor.submit(()->job(op));
        }
        JSONArray list=new JSONArray();
        for(String id:sources()){
            JSONObject s=scores.get(id);
            list.put(new JSONObject().put("id",id).put("custom",extra.contains(id))
                .put("status",s==null?"":s.optString("status")).put("speed",s==null?0:s.optLong("speed"))
                .put("latency",s==null?0:s.optLong("latency")));
        }
        JSONObject obj=new JSONObject().put("platform","android").put("current",cfg.getString("version"))
            .put("status",status).put("retry",retry).put("message",message).put("received",received)
            .put("source",preferred).put("using",current).put("connecting",connecting).put("sources",list)
            .put("testing",testing).put("probing",probing).put("switching",switching)
            .put("checkedVia",checkedVia).put("speed",now()-lastTick>2000?0:speed);
        JSONObject rel=release;
        if(rel!=null)obj.put("latest",rel.getString("version")).put("notes",rel.getJSONArray("notes"))
            .put("size",rel.getJSONObject("assets").getJSONObject(APK).getLong("size"));
        return obj;
    }
}
