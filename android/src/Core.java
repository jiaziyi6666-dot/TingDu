package study.tingdu.reader;
import android.content.Context;
import android.util.Base64;
import android.util.Xml;
import android.util.AtomicFile;
import org.xmlpull.v1.XmlPullParser;
import java.util.zip.*;
import java.net.*;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

class Core{
 final Context context;
 final String secret=UUID.randomUUID().toString().replace("-","");
 final String host,base;
 final ServerSocket srv;
 final File home;
 final ExecutorService net=Executors.newFixedThreadPool(8), worker=Executors.newSingleThreadExecutor();
 final Set<String> pending=Collections.synchronizedSet(new HashSet<String>());
 final Set<String> stopped=Collections.synchronizedSet(new HashSet<String>());
 final Sync sync;
 final Updates updates;
 final CourseAudio courseAudio;
 static String ID="[0-9a-f]{32}",FILE="(?:(?:fast|slow)\\.(?:mp3|wav|mp4)|text\\.txt)";
 static final Charset utf=StandardCharsets.UTF_8;
 static final Pattern STATEKEY=Pattern.compile("(?:fav|done):(?:b(?:1000|[1-9]\\d{0,2})|u[0-9a-f]{32}-\\d{1,5})|(?:hide|pos):[0-9a-f]{32}|resume|prefs");
 static final Pattern RANGE=Pattern.compile("bytes=(\\d*)-(\\d*)");
 Core(Context ctx)throws Exception{
  context=ctx;courseAudio=new CourseAudio(ctx.getAssets());home=new File(ctx.getFilesDir(),"library");home.mkdirs();sync=new Sync(this);updates=new Updates(this);
  for(JSONObject m:items())if(active(m))save(m,"paused",m.optInt("progress"),"已保留上次的原文和成品，可以继续生成。");
  srv=new ServerSocket(0,24,InetAddress.getByName("127.0.0.1"));
  host="127.0.0.1:"+srv.getLocalPort();base="http://"+host+"/"+secret+"/";
  new Thread(()->{while(!srv.isClosed())try{Socket s=srv.accept();net.execute(()->serve(s));}catch(IOException e){if(srv.isClosed())return;}},"Tingdu-UI").start();
 }
 static boolean mediaName(String p){return p!=null&&p.matches("(?:sound/[0-9]{1,4}[ab]\\.mp3|files/"+ID+"/"+FILE+")");}
 static String mime(String p){
  if(p.endsWith(".html"))return "text/html";if(p.endsWith(".css"))return "text/css";
  if(p.endsWith(".js"))return "text/javascript";if(p.endsWith(".svg"))return "image/svg+xml";
  if(p.endsWith(".json"))return "application/json";if(p.endsWith(".mp3"))return "audio/mpeg";
  if(p.endsWith(".wav"))return "audio/wav";if(p.endsWith(".mp4"))return "video/mp4";
  return "text/plain";
 }
 File dir(String id){
  if(id==null||!id.matches(ID))throw new IllegalArgumentException("作品编号错误");return new File(home,id);
 }
 File mediaFile(String path){String[] a=path.split("/");return new File(dir(a[1]),a[2]);}
 InputStream stream(String path)throws IOException{
  if(!mediaName(path))throw new IOException("未找到文件");
  if(path.startsWith("sound/"))return courseAudio.open(path);
  return new FileInputStream(mediaFile(path));
 }
 static String line(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  for(int i=0;i<16384;i++){int x=in.read();if(x==-1||x=='\n')break;if(x!='\r')b.write(x);}
  return b.toString("ISO-8859-1");
 }
 static long transfer(InputStream in,OutputStream out,long n)throws IOException{
  byte[] b=new byte[65536];long m=n;
  while(m>0){int r=in.read(b,0,(int)Math.min(b.length,m));if(r<0)break;if(r==0)continue;out.write(b,0,r);m-=r;}
  return n-m;
 }
 static byte[] bytes(InputStream in,int max)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();long n=transfer(in,b,(long)max+1);
  if(n>max)throw new IOException("文件太大，请分篇导入。");return b.toByteArray();
 }
 static void atomic(File f,String s)throws IOException{
  AtomicFile af=new AtomicFile(f);FileOutputStream out=af.startWrite();
  try{out.write(s.getBytes(utf));af.finishWrite(out);}catch(Exception e){af.failWrite(out);throw new IOException(e);}
 }
 static String read(File f)throws IOException{return new String(Files.readAllBytes(f.toPath()),utf);}
 static JSONObject from(File f)throws Exception{return f.exists()?new JSONObject(read(f)):new JSONObject();}
 synchronized JSONObject item(String id)throws Exception{
  JSONObject o=from(new File(dir(id),"meta.json"));if(!id.equals(o.optString("id")))throw new IOException("作品不存在。");return o;
 }
 synchronized List<JSONObject> items(){
  List<JSONObject> res=new ArrayList<>();File[] files=home.listFiles();if(files!=null)for(File f:files)if(f.isDirectory()&&f.getName().matches(ID))try{res.add(item(f.getName()));}catch(Exception ignored){}
  res.sort((a,b)->Long.compare(b.optLong("created"),a.optLong("created")));return res;
 }
 synchronized void save(JSONObject m,String status,int pct,String msg)throws Exception{
  m.put("updated",Math.max(m.optLong("updated")+1,System.currentTimeMillis())).put("progress",pct).put("message",msg).put("status",status);
  atomic(new File(dir(m.getString("id")),"meta.json"),m.toString());
 }
 static boolean active(JSONObject m){return "queued".equals(m.optString("status"))||"working".equals(m.optString("status"));}
 boolean busy(){return !pending.isEmpty();}
 static JSONObject brief(JSONObject m)throws Exception{
  JSONObject r=new JSONObject();
  for(String k:new String[]{"id","title","created","updated","status","progress","message","want","video"})r.put(k,m.opt(k));
  JSONObject clips=new JSONObject();JSONArray lines=new JSONArray();
  for(String k:new String[]{"fast","slow"}){
   JSONObject v=m.getJSONObject("clips").optJSONObject(k);
   if(v==null)continue;
   clips.put(k,new JSONObject().put("audio",v.getString("audio")).put("video",v.optBoolean("video")).put("duration",v.getDouble("duration")));
   if(lines.length()==0){JSONArray ps=v.getJSONArray("parts");for(int j=0;j<ps.length();j++)lines.put(ps.getJSONObject(j).getString("text"));}
  }
  return r.put("clips",clips).put("lines",lines);
 }
 JSONArray list()throws Exception{JSONArray arr=new JSONArray();for(JSONObject m:items())arr.put(brief(m));return arr;}
 synchronized JSONObject state(JSONObject updates)throws Exception{
  File f=new File(home,"progress.json");JSONObject st=from(f);
  if(updates!=null){
   Iterator<String> it=updates.keys();
   while(it.hasNext()){
    String k=it.next();JSONArray v=updates.optJSONArray(k),old=st.optJSONArray(k);
    if(v==null||v.length()!=2||v.toString().length()>2050||v.optLong(0)>System.currentTimeMillis()+86400000||!STATEKEY.matcher(k).matches())continue;
    if(old==null||v.getLong(0)>=old.getLong(0))st.put(k,v);
   }
   atomic(f,st.toString());
  }
  return st;
 }
 synchronized JSONObject launch(JSONObject payload)throws Exception{
  JSONObject m;String id;
  if(payload.has("id")){
   id=payload.getString("id");m=item(id);if(pending.contains(id))return brief(m);
   if(payload.optBoolean("video"))m.put("video",true);
   if(payload.optBoolean("both"))m.put("want",new JSONArray().put("fast").put("slow"));
  }else{
   String text=payload.getString("text");if(text.length()>30000||!Pattern.compile("[a-zA-Z]").matcher(text).find())throw new IOException("请导入 30000 字符以内的英文。");
   String title=payload.optString("title").trim();if(title.isEmpty())title=text.trim().split("\n")[0];
   id=UUID.randomUUID().toString().replace("-","");dir(id).mkdirs();atomic(new File(dir(id),"text.txt"),text);
   JSONArray want=payload.getJSONArray("want");
   if(want.length()<1||want.length()>2)throw new IOException("请选择声音。");
   for(int j=0;j<want.length();j++)if(!want.getString(j).matches("(fast|slow)"))throw new IOException("声音无效。");
   m=new JSONObject().put("id",id).put("created",System.currentTimeMillis()).put("title",title.substring(0,Math.min(title.length(),80))).put("video",payload.optBoolean("video")).put("want",want).put("clips",new JSONObject());
  }
  save(m,"queued",0,"原文已保存，等待生成");pending.add(id);stopped.remove(id);worker.submit(()->run(id));return brief(m);
 }
 void check(String id)throws InterruptedException{if(stopped.contains(id))throw new InterruptedException();}
 interface Progress {void set(double pct,String msg)throws Exception;}
 void run(String id){
  try{
   JSONObject m=item(id),clips=m.getJSONObject("clips");JSONArray want=m.getJSONArray("want");
   save(m,"working",1,"正在加载离线语音模型");
   List<String> todo=new ArrayList<>();
   for(int i=0;i<want.length();i++)if(!clips.has(want.getString(i)))todo.add(want.getString(i));
   if(m.getBoolean("video"))for(int i=0;i<want.length();i++){
    String k=want.getString(i);if(!clips.has(k)||!clips.getJSONObject(k).optBoolean("video"))todo.add(k+".mp4");
   }
   String txt=read(new File(dir(id),"text.txt"));Speak synth=null;
   try{
    for(int i=0;i<todo.size();i++){
     check(id);String key=todo.get(i);boolean vid=key.endsWith(".mp4");String voice=key.startsWith("fast")?"fast":"slow";
     String prefix=(voice.equals("fast")?"快女声":"慢男声")+(vid?"视频":"音频")+" · ";
     final int k=i;
     final long[] last={0L};
     Progress progress=(p,msg)->{check(id);long t=System.currentTimeMillis();if(t-last[0]>480||p>=1||p==0){last[0]=t;save(m,"working",1+(int)(98*(k+p)/todo.size()),prefix+msg);}};
     progress.set(0,"准备中");
     if(!vid){
      if(synth==null)synth=new Speak(context);
      JSONObject c=synth.speak(txt,voice,dir(id),progress);
      clips.put(voice,c);
     }else{
      if(synth!=null){synth.close();synth=null;}
      JSONObject c=clips.getJSONObject(voice);
      Movie.create(dir(id),voice,c,progress);
      c.put("video",true);
     }
     save(m,"working",1+(i+1)*98/todo.size(),prefix+"已完成");
    }
   }finally{if(synth!=null)synth.close();}
   save(m,"ready",100,"生成完成");
  }catch(Throwable t){
    android.util.Log.e("Tingdu","Generation failed",t);
    try{
     JSONObject m=item(id);String msg=t instanceof InterruptedException?"已暂停，可继续生成。":t instanceof OutOfMemoryError?"内存不足，请关闭其他应用后重试。":"生成未完成。"+String.valueOf(t.getMessage());
     save(m,t instanceof InterruptedException?"paused":"error",m.optInt("progress"),msg.substring(0,Math.min(200,msg.length())));
    }catch(Throwable ignored){}
  }finally{
   for(String s:new String[]{"fast.tmp.wav","slow.tmp.wav","temp.mp4","sound.tmp.aac","input.tmp.pcm"})new File(dir(id),s).delete();
   pending.remove(id);stopped.remove(id);
  }
 }
 static String parse(JSONObject p)throws Exception{
  byte[] data=Base64.decode(p.getString("data"),Base64.DEFAULT);
  String file=p.getString("name").toLowerCase(Locale.US),text="";
  if(data.length>16777216)throw new IOException("文件超过 16 MB。");
  if(file.endsWith(".docx")){
    try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data))){
     ZipEntry z;boolean found=false;
     while((z=zip.getNextEntry())!=null){
      if(z.getName().equals("word/document.xml")){
       found=true;
       byte[] xml=bytes(zip,24*1024*1024);
       XmlPullParser x=Xml.newPullParser();x.setInput(new ByteArrayInputStream(xml),null);StringBuilder sb=new StringBuilder();
       while(x.next()!=XmlPullParser.END_DOCUMENT){
        if(x.getEventType()==XmlPullParser.START_TAG&&"t".equals(x.getName()))sb.append(x.nextText());
        else if(x.getEventType()==XmlPullParser.END_TAG&&("p".equals(x.getName())||"br".equals(x.getName())))sb.append('\n');
        else if(x.getEventType()==XmlPullParser.START_TAG&&"tab".equals(x.getName()))sb.append(' ');
       }
       text=sb.toString();break;
      }
     }
     if(!found)throw new IOException("请使用标准 DOCX 文档。");
    }
  }else if(file.matches(".*\\.(txt|md|srt|lrc|text|csv)$")){
    if(data.length>2&&((data[0]==-1&&data[1]==-2)||(data[0]==-2&&data[1]==-1)))text=new String(data,StandardCharsets.UTF_16);
    else{text=new String(data,utf);if(text.contains("\ufffd"))text=new String(data,"GB18030");}
  }else throw new IOException("手机支持 TXT、MD、DOCX、SRT 或 LRC 文件。");
  if(text.length()>100000)throw new IOException("文字太多，请分章节导入。");
  return text.replace("\ufeff","").replace("\r\n","\n").replace('\r','\n');
 }
 Object api(String act,JSONObject p)throws Exception{
  File draft=new File(home,"draft.json");
  switch(act){
   case "ping":return new JSONObject();
   case "update":return updates.action(p.optString("action","status"),p);
   case "boot":return new JSONObject().put("platform","android").put("draft",from(draft)).put("history",list()).put("state",state(null));
   case "state":return new JSONObject().put("state",state(p));
   case "draft":atomic(draft,p.toString());return new JSONObject();
   case "item":return item(p.getString("id")).put("text",read(new File(dir(p.getString("id")),"text.txt")));
   case "list":return list();
   case "cancel":stopped.add(p.getString("id"));return new JSONObject();
   case "create":return launch(p);
   case "parse":return new JSONObject().put("text",parse(p));
   default:if(act.startsWith("pair"))return sync.action(act,p);throw new IOException("不支持此操作。");
  }
 }
 static void headers(OutputStream out,String status,String type,long size,String extra)throws IOException{
  out.write(("HTTP/1.1 "+status+"\r\nContent-Type: "+type+"\r\nContent-Length: "+size+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: same-origin\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: android-webview-video-poster:; media-src 'self' blob:; frame-ancestors 'none'; base-uri 'none'; object-src 'none'\r\nConnection: close\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));
 }
 static void send(OutputStream out,String status,Object obj)throws IOException{
  byte[] data=obj.toString().getBytes(utf);
  headers(out,status,"application/json; charset=utf-8",data.length,"");out.write(data);out.flush();
 }
 void serve(Socket s){
  try(Socket conn=s;InputStream in=new BufferedInputStream(conn.getInputStream());OutputStream out=new BufferedOutputStream(conn.getOutputStream())){
   s.setSoTimeout(20000);
   String[] request=line(in).split(" ");if(request.length<2)return;
   Map<String,String> h=new HashMap<>();for(int i=0;i<80;i++){
    String l=line(in);if(l.length()==0)break;int j=l.indexOf(':');if(j>0)h.put(l.substring(0,j).toLowerCase(Locale.US),l.substring(j+1).trim());
   }
   String path=request[1].split("\\?")[0];
   if(!host.equals(h.get("host"))||!path.startsWith("/"+secret+"/")){
     send(out,"403 Forbidden",new JSONObject().put("error","本机地址已失效，请重启应用。"));return;
   }
   // Some older WebViews report an opaque POST origin. A per-process header
   // authenticates local API calls even when the provider reports "null".
   boolean post="POST".equals(request[0]);
   if(post&&!secret.equals(h.get("x-tingdu-session"))){
     send(out,"403 Forbidden",new JSONObject().put("error","本地会话已失效，请重启应用。"));return;
   }
   String origin=h.get("origin");
   if(origin!=null&&!("http://"+host).equals(origin)&&!(post&&"null".equals(origin))){
     send(out,"403 Forbidden",new JSONObject().put("error","无法识别本机请求来源。"));return;
   }
   path=path.substring(secret.length()+2);if(path.isEmpty())path="index.html";
   if(request[0].equals("POST")&&path.startsWith("api/")){
    try{
     int size=Integer.parseInt(h.get("content-length"));if(size<0||size>24000000)throw new IOException("文件太大。");
     byte[] data=new byte[size];new DataInputStream(in).readFully(data);
     send(out,"200 OK",api(path.substring(4),new JSONObject(new String(data,utf))));
    }catch(Exception e){send(out,"400 Bad Request",new JSONObject().put("error",String.valueOf(e.getMessage())));}
    return;
   }
   if(!mediaName(path)&&!path.matches("index\\.html|ui\\.js|style\\.css|course\\.json|logo\\.svg")){send(out,"404 Not Found","{}");return;}
   try(InputStream file=mediaName(path)?stream(path):context.getAssets().open("site/"+path)){
    long total=path.startsWith("files/")?mediaFile(path).length():file.available();
    long start=0,end=total-1;String status="200 OK",extra="Accept-Ranges: bytes\r\n";
    if(h.containsKey("range")){
     Matcher m=RANGE.matcher(h.get("range"));if(!m.matches()){send(out,"416 Range Not Satisfiable","{}");return;}
     if(m.group(1).isEmpty())start=Math.max(0,total-Long.parseLong(m.group(2)));
     else{start=Long.parseLong(m.group(1));if(!m.group(2).isEmpty())end=Math.min(end,Long.parseLong(m.group(2)));}
     if(start>end){send(out,"416 Range Not Satisfiable","{}");return;}
     status="206 Partial Content";extra+="Content-Range: bytes "+start+"-"+end+"/"+total+"\r\n";
    }
    headers(out,status,mime(path)+(mediaName(path)?"":"; charset=utf-8"),end-start+1,extra);
    if(!request[0].equals("HEAD")){
     long n=start;while(n>0){long v=file.skip(n);if(v<=0){if(file.read()==-1)break;v=1;}n-=v;}
     transfer(file,out,end-start+1);
    }
    out.flush();
   }
  }catch(Exception ignored){}
 }
}
