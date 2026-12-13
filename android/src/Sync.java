package study.tingdu.reader;
import android.content.*;
import java.util.*;
import java.util.zip.*;
import java.util.regex.Pattern;
import java.net.*; import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import java.nio.file.*;
import java.io.*;
import org.json.*;
import static study.tingdu.reader.Core.*;

final class Sync {
 final Core app;
 final SharedPreferences prefs;
 volatile boolean cancelled;
 volatile JSONObject display=new JSONObject();
 volatile Thread worker;
 volatile HttpsURLConnection open;
 String address,token,nonce;
 SSLSocketFactory sock;
 byte[] cert;
 Sync(Core c){app=c;prefs=app.context.getSharedPreferences("local",0);}
 boolean busy(){return worker!=null&&worker.isAlive();}
 synchronized JSONObject action(String method,JSONObject p)throws Exception{
   if(method.equals("pairHosts"))return new JSONObject().put("hosts",new JSONArray().put(prefs.getString("host","")));
   if(method.equals("pairStop")){cancelled=true;if(open!=null)open.disconnect();return new JSONObject().put("status","off");}
   if(method.equals("pairStart")){
     if(busy())throw new IOException("请等待上次同步结束。");
     String input=p.getString("host").trim();if(!input.contains(":"))input+=":47601";
     if(!input.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}:[0-9]{2,5}"))throw new IOException("请按电脑显示的格式输入，例如 192.168.1.8:47601");
     String[] pair=input.split(":");int port=Integer.parseInt(pair[1]);InetAddress ip=InetAddress.getByName(pair[0]);
     if(!ip.isSiteLocalAddress()||port>65535||port<1024||!ip.getHostAddress().equals(pair[0]))throw new IOException("请填写电脑显示的局域网地址和端口。");
     address=input;token="";cancelled=false;cert=null;
     show("connecting","正在连接电脑…",null);
     worker=new Thread(this::exchange,"Tingdu-Sync");worker.start();
   }
   return display;
 }
 void show(String status,String message,String pin){
    try{JSONObject j=new JSONObject().put("status",status).put("message",message);if(pin!=null)j.put("pin",pin);display=j;}catch(JSONException ignored){}
 }
 void check()throws IOException{if(cancelled)throw new IOException("同步已取消。");}
 static String hex(byte[] bytes){
   StringBuilder b=new StringBuilder();
   for(byte v:bytes)b.append(String.format(Locale.US,"%02x",v&255));
   return b.toString();
 }
 void verify()throws Exception{
   SecureRandom random=new SecureRandom();byte[] n=new byte[32];random.nextBytes(n);nonce=hex(n);
   SSLContext ctx=SSLContext.getInstance("TLS");
   ctx.init(null,new TrustManager[]{new X509TrustManager(){
     public void checkClientTrusted(X509Certificate[] cs,String authType)throws CertificateException{throw new CertificateException();}
     public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
     public void checkServerTrusted(X509Certificate[] chain,String type)throws CertificateException{
        if(chain==null||chain.length!=1)throw new CertificateException("证书链无效");
        X509Certificate x=chain[0];
        try{x.checkValidity();x.verify(x.getPublicKey());}catch(Exception e){throw new CertificateException(e);}
        if(!x.getSubjectX500Principal().getName().equals("CN=Tingdu Local Pair"))throw new CertificateException("配对目标不正确");
        byte[] encoded=x.getEncoded();
        if(cert==null)cert=encoded;
        else if(!MessageDigest.isEqual(cert,encoded))throw new CertificateException("配对目标发生改变。");
     }
   }},random);
   sock=ctx.getSocketFactory();
 }
 JSONObject post(String path,JSONObject p,File upload,File download)throws Exception{
   check();
   HttpsURLConnection c=(HttpsURLConnection)new URL("https://"+address+"/"+path).openConnection(Proxy.NO_PROXY);
   open=c;
   try{
     c.setSSLSocketFactory(sock);
     c.setHostnameVerifier((host,session)->{
      try{return cert!=null&&MessageDigest.isEqual(cert,session.getPeerCertificates()[0].getEncoded())&&host.equals(address.split(":")[0]);}
      catch(Exception e){return false;}
     });
     c.setRequestMethod("POST");c.setInstanceFollowRedirects(false);c.setDoOutput(true);c.setUseCaches(false);
     c.setRequestProperty("Connection","close");c.setRequestProperty("Content-Type",upload!=null?"application/zip":"application/json");
     c.setConnectTimeout(9000);c.setReadTimeout(125000);
     if(!token.isEmpty())c.setRequestProperty("X-Tingdu",token);
     byte[] payload=p.toString().getBytes(utf);
     c.setFixedLengthStreamingMode(upload==null?payload.length:upload.length());
     try(OutputStream out=c.getOutputStream()){
        if(upload!=null){try(InputStream in=new FileInputStream(upload)){transfer(in,out,Long.MAX_VALUE);}}
        else out.write(payload);
     }
     if(c.getResponseCode()!=200){
       try(InputStream in=c.getErrorStream()){
         JSONObject error=in==null?new JSONObject():new JSONObject(new String(bytes(in,3000),utf));
         throw new IOException(error.optString("error","电脑端拒绝了本次连接。"));
       }
     }
     try(InputStream in=c.getInputStream()){
       if(download!=null){
          long total=c.getContentLengthLong();if(total<=0||total>2147483648L)throw new IOException("作品太大。");
          try(OutputStream out=new BufferedOutputStream(new FileOutputStream(download))){if(transfer(in,out,total)!=total)throw new IOException("作品未传完。");}
          return new JSONObject();
       }
       return new JSONObject(new String(bytes(in,5000000),utf));
     }
   }finally{c.disconnect();open=null;}
 }
 static int mask(JSONObject m)throws Exception{
   int v=0;JSONObject clips=m.getJSONObject("clips");
   if(clips.has("fast"))v|=clips.getJSONObject("fast").optBoolean("video")?3:1;
   if(clips.has("slow"))v|=clips.getJSONObject("slow").optBoolean("video")?12:4;
   return v;
 }
 static Set<String> names(JSONObject m)throws Exception{
   Set<String> names=new HashSet<>();names.add("meta.json");names.add("text.txt");
   JSONObject clips=m.getJSONObject("clips");
   if(clips.length()==0||clips.length()>2)throw new IOException("作品数据无效。");
   Iterator<String> keys=clips.keys();
   while(keys.hasNext()){
     String voice=keys.next();JSONObject c=clips.getJSONObject(voice);String audio=c.getString("audio");
     if(!voice.matches("fast|slow")||!audio.matches(voice+"\\.(mp3|wav)")||c.getJSONArray("parts").length()>5000)throw new IOException("作品数据无效。");
     names.add(audio);if(c.optBoolean("video"))names.add(voice+".mp4");
   }
   return names;
 }
 void pack(JSONObject m,File file)throws Exception{
    File d=app.dir(m.getString("id"));
    try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){
      z.setLevel(1);
      for(String name:names(m)){
        check();z.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(new File(d,name))){transfer(in,z,Long.MAX_VALUE);}z.closeEntry();
      }
    }
 }
 void unpack(String id,File file)throws Exception{
   File dir=app.dir(id);File temp=Files.createTempDirectory(app.home.toPath(),"recv").toFile();
   try(ZipFile z=new ZipFile(file)){
     if(z.size()>6||z.getEntry("meta.json")==null)throw new IOException("传输文件损坏。");
     JSONObject received;
     try(InputStream in=z.getInputStream(z.getEntry("meta.json"))){received=new JSONObject(new String(bytes(in,12000000),utf));}
     if(!id.equals(received.getString("id"))||!"ready".equals(received.getString("status")))throw new IOException("作品信息不一致。");
     Set<String> required=names(received);
     if(required.size()!=z.size())throw new IOException("作品不完整。");
     long size=0;
     for(String name:required){
       check();ZipEntry entry=z.getEntry(name);if(entry==null||entry.getSize()<0||(size+=entry.getSize())>2147483648L)throw new IOException("作品不完整或过大。");
       if(name.equals("meta.json"))continue;
       try(InputStream in=z.getInputStream(entry);OutputStream out=new FileOutputStream(new File(temp,name))){
         if(transfer(in,out,entry.getSize())!=entry.getSize())throw new IOException("作品未传完。");
       }
     }
     synchronized(app){
       if(new File(dir,"meta.json").isFile()){
         JSONObject saved=app.item(id);
         if(!"ready".equals(saved.optString("status"))||!read(new File(dir,"text.txt")).equals(read(new File(temp,"text.txt"))))throw new IOException("本地作品有冲突，已保留原作。");
         JSONObject before=saved.getJSONObject("clips"),after=received.getJSONObject("clips");
         for(String v:new String[]{"fast","slow"})if(before.has(v)&&(!after.has(v)||before.getJSONObject(v).optBoolean("video")||!after.getJSONObject(v).optBoolean("video"))){
           after.put(v,before.getJSONObject(v));
           new File(temp,before.getJSONObject(v).getString("audio")).delete();new File(temp,v+".mp4").delete();
         }
         received.put("want",after.names());
       }
       dir.mkdirs();
       for(String f:names(received))if(new File(temp,f).isFile())Files.move(new File(temp,f).toPath(),new File(dir,f).toPath(),StandardCopyOption.REPLACE_EXISTING);
       app.save(received,"ready",100,"已从电脑同步");
     }
   }finally{File[] fs=temp.listFiles();if(fs!=null)for(File f:fs)f.delete();temp.delete();}
 }
 void exchange(){
  try{
   verify();
   long begin=System.currentTimeMillis();String pin=null;
   while(token.isEmpty()){
    if(System.currentTimeMillis()-begin>235000)throw new IOException("本次配对已到期。");
    JSONObject hello=post("hello",new JSONObject().put("nonce",nonce),null,null);
    if(pin==null){
       MessageDigest md=MessageDigest.getInstance("SHA-256");md.update(cert);byte[] hash=md.digest(nonce.getBytes(StandardCharsets.US_ASCII));
       pin=String.format(Locale.US,"%06d",Long.parseLong(hex(hash).substring(0,8),16)%1000000L);
       show("pending","请在电脑上确认。",pin);
    }
    token=hello.optString("access","");
    if(token.isEmpty())Thread.sleep(1000);
   }
   prefs.edit().putString("host",address).apply();
   show("sending","正在合并收藏、掌握状态和阅读进度…",null);
   JSONObject got=post("merge",new JSONObject().put("state",app.state(null)),null,null);
   app.state(got.getJSONObject("state"));
   JSONObject remote=got.getJSONObject("works");
   Map<String,Integer> local=new HashMap<>();List<JSONObject> outbound=new ArrayList<>();List<String> inbound=new ArrayList<>();
   for(JSONObject item:app.items()){
    if(!item.getString("status").equals("ready"))continue;
    String id=item.getString("id");int has=mask(item);local.put(id,has);
    if((has&~remote.optInt(id))!=0)outbound.add(item);
   }
   for(Iterator<String> it=remote.keys();it.hasNext();){
     String id=it.next();
     if(!id.matches(ID))throw new IOException("作品 ID 无效");
     if((remote.getInt(id)&~local.getOrDefault(id,0))!=0)inbound.add(id);
   }
   int up=0,down=0;
   for(JSONObject item:outbound){
     show("sending","发送到电脑 · "+(up+1)+" / "+outbound.size(),null);
     File temp=File.createTempFile("fromPhone",".zip",app.context.getCacheDir());
     try{pack(item,temp);post("push/"+item.getString("id"),new JSONObject(),temp,null);up++;}finally{temp.delete();}
   }
   for(String id:inbound){
     show("sending","从电脑接收 · "+(down+1)+" / "+inbound.size(),null);
     File temp=File.createTempFile("fromPC",".zip",app.context.getCacheDir());
     try{post("pull/"+id,new JSONObject(),null,temp);unpack(id,temp);down++;}finally{temp.delete();}
   }
   post("done",new JSONObject().put("sent",up).put("received",down),null,null);
   show("done","收藏和进度已合并，收到 "+down+" 篇，发出 "+up+" 篇。",null);
  }catch(Exception e){
    android.util.Log.w("Tingdu","Sync "+e.getClass().getSimpleName());
    show("error",cancelled?"本次同步已取消。":"连接没有完成。请确认两端在同一网络、电脑已开启本次同步，且地址和端口正确。如果 Windows 询问网络权限，只在可信的专用网络上允许。"+(e.getMessage()!=null&&e.getMessage().matches(".*[\\u4e00-\\u9fff].*")?" "+e.getMessage():""),null);
  }finally{token="";nonce=null;cert=null;}
 }
}

