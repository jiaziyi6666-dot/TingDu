package study.tingdu.reader;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;
import java.nio.file.*;
import org.json.*;
import android.content.Context;
import static study.tingdu.reader.Core.*;

final class Speak implements AutoCloseable {
 static final int RATE=24000;
 final OrtEnvironment env;
 final OrtSession sess;
 final Map<String,String> dic=new HashMap<>(167000);
 final int[] vocab=new int[65536];
 final float[] styles=new float[2*510*256];
 static final String[] alphabet={"ˈeɪ","bˈi","sˈi","dˈi","ˈi","ˈɛf","ʤˈi","ˈeɪʧ","ˈaɪ","ʤˈeɪ","kˈeɪ","ˈɛl","ˈɛm","ˈɛn","ˈoʊ","pˈi","kjˈu","ˈɑɹ","ˈɛs","tˈi","jˈu","vˈi","dˈʌbəljˌu","ˈɛks","wˈaɪ","zˈi"};
 static final String[] small="zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
 static final String[] tens="zero ten twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
 static final String vowels="aeiouɑɒæəɛɜɪɔʊʌɚᵻ";
 Speak(Context ctx)throws Exception{
  File model=new File(ctx.getFilesDir(),"kokoro-1.0-q8-timing.onnx");
  if(!model.isFile()||model.length()<90000000L){
   File tmp=new File(ctx.getFilesDir(),"voice.part");
   try(InputStream in=ctx.getAssets().open("model/compact.onnx");OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){transfer(in,out,Long.MAX_VALUE);}
   Files.move(tmp.toPath(),model.toPath(),StandardCopyOption.REPLACE_EXISTING);
  }
  try(BufferedReader r=new BufferedReader(new InputStreamReader(ctx.getAssets().open("model/words.tsv"),utf))){
   String s;while((s=r.readLine())!=null){int ix=s.indexOf('\t');if(ix>0)dic.put(s.substring(0,ix),s.substring(ix+1));}
  }
  Arrays.fill(vocab,-1);
  try(BufferedReader r=new BufferedReader(new InputStreamReader(ctx.getAssets().open("model/vocab.txt"),utf))){
   String s;while((s=r.readLine())!=null){String[] p=s.split(" ");vocab[Integer.parseInt(p[0])]=Integer.parseInt(p[1]);}
  }
  try(InputStream in=ctx.getAssets().open("model/voice.bin")){
   ByteBuffer.wrap(bytes(in,styles.length*4)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(styles);
  }
  env=OrtEnvironment.getEnvironment();
  try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
   opts.setIntraOpNumThreads(Math.min(4,Math.max(1,Runtime.getRuntime().availableProcessors()/2)));opts.setInterOpNumThreads(1);
   opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);opts.setCPUArenaAllocator(false);
   sess=env.createSession(model.getAbsolutePath(),opts);
  }
 }
 @Override public void close()throws Exception{sess.close();dic.clear();}
 static String simple(String s){return s.replaceAll("^[^A-Za-z0-9$]+|[^A-Za-z0-9%]+$","").toLowerCase(Locale.US);}
 static String mark(String word){
  String s=word.replaceAll("[\"')\\]}]+$","");
  if(s.matches("(?i)(Mr|Mrs|Dr|Ms|Jr|Sr|Prof|St|vs|etc|[a-z]|([a-z]\\.)+[a-z])\\."))return "";
  if(s.length()==0)return "";
  String c=s.substring(s.length()-1);return "?!.,;:".contains(c)?c:"";
 }
 static String number(int n){
  if(n<20)return small[n];
  if(n<100)return tens[n/10]+(n%10==0?"":" "+number(n%10));
  if(n<1000)return small[n/100]+" hundred"+(n%100==0?"":" "+number(n%100));
  int scale=n<1000000?1000:1000000;
  return number(n/scale)+(scale==1000?" thousand":" million")+(n%scale==0?"":" "+number(n%scale));
 }
 String sayNumber(String s){
  String v=s.replace(",","").replace("$","").replace("%","");
  if(!v.matches("[0-9]+(?:[.:][0-9]+)?"))return "";
  String[] p=v.split("[:.]");
  if(s.startsWith("$")&&p[0].length()<=9&&(p.length==1||p[1].length()<=2)){
   int dollars=Integer.parseInt(p[0]),cents=p.length==1?0:Integer.parseInt(p[1])*(p[1].length()==1?10:1);
   String label=dollars>0||cents==0?number(dollars)+(dollars==1?" dollar":" dollars"):"";
   if(cents>0)label+=(dollars>0?" and ":"")+number(cents)+(cents==1?" cent":" cents");
   return label;
  }
  StringBuilder b=new StringBuilder();
  if(p[0].length()>9||p[0].startsWith("0")&&p[0].length()>1){for(char ch:p[0].toCharArray())b.append(small[ch-'0']).append(' ');}
  else b.append(number(Integer.parseInt(p[0])));
  if(p.length>1){
   if(v.contains(":")&&p[1].length()<=2){
    int num=Integer.parseInt(p[1]);if(num>0)b.append(num<10?" oh ":" ").append(number(num));
   }else{b.append(" point ");for(char c:p[1].toCharArray())b.append(small[c-'0']).append(" ");}
  }
  if(s.startsWith("$"))b.append(" dollars");if(s.endsWith("%"))b.append(" percent");
  return b.toString();
 }
 String letters(String word){
  StringBuilder b=new StringBuilder();
  for(char ch:word.toLowerCase(Locale.US).toCharArray()){
   if(ch>='a'&&ch<='z')b.append(alphabet[ch-'a']).append(' ');
   else if(ch>='0'&&ch<='9')b.append(dic.get(small[ch-'0'])).append(' ');
  }
  return b.toString().trim();
 }
 String pronounce(String w,String original){
  if(w.isEmpty()){
    if(original.equals("&"))return "ənd";if(original.equals("+"))return "plˈʌs";if(original.equals("="))return "ˈiːkwəlz";return "ə";
  }
  if(w.matches("\\$?[0-9][0-9:.,]*%?")){
    String words=sayNumber(w);
    if(!words.isEmpty()){StringBuilder p=new StringBuilder();for(String n:words.split(" +"))p.append(dic.getOrDefault(n,letters(n))).append(' ');return p.toString().trim();}
  }
  if(original.matches("(?i)dr\\."))return "dˈɑktɚ";
  if(original.matches("(?i)mr\\."))return "mˈɪstɚ";
  if(original.matches("(?i)mrs\\."))return "mˈɪsɪz";
  if(original.matches("(?i)prof\\."))return "pɹəfˈɛsɚ";
  if(original.matches("(?i)[ap]\\.m\\.?"))return letters(w);
  if(original.matches("(US|USA|UK|AI|TV|BBC|FBI|ID|PC|USB|GPS|VIP|IT|CEO|UFO|CD|DVD|USB|API|MBA|DIY|SMS|URL|PDF|EU|FAQ|WiFi)[.,?!]?")&&!w.equals("wifi"))return letters(w);
  if(dic.containsKey(w))return dic.get(w);
  if(w.contains("-")||w.contains("/")||w.contains(".")){
   StringBuilder b=new StringBuilder();for(String t:w.split("[-/.]+"))if(!t.isEmpty())b.append(pronounce(t,t)).append(' ');return b.toString().trim();
  }
  String[] suff={"'s","'ll","'ve","'d","'re","'m","ied","ed","ing","s","ly","er","able","less","ness","ful","ment","ers"};
  for(String suf:suff)if(w.endsWith(suf)&&w.length()>suf.length()){
    String stem=w.substring(0,w.length()-suf.length());
    if(suf.equals("ied"))stem+="y";
    if(!dic.containsKey(stem)&&dic.containsKey(stem+"e"))stem+="e";
    if(!dic.containsKey(stem)&&stem.length()>2&&stem.endsWith(stem.substring(stem.length()-1)+stem.substring(stem.length()-1)))stem=stem.substring(0,stem.length()-1);
    if(!dic.containsKey(stem))continue;
    String a=dic.get(stem);
    switch(suf){
    case "'s":case "s":return a+(a.matches(".*[szʧʤʃʒ]$")?"ɪz":a.matches(".*[ptkfθ]$")?"s":"z");
    case "ed":case "ied":return a+(a.matches(".*[td]$")?"ɪd":a.matches(".*[pksʧʃfθ]$")?"t":"d");
    case "ing":return a+"ɪŋ";case "ly":return a+"li";case "er":return a+"ɚ";
    case "ers":return a+"ɚz";case "'ve":return a+"əv";case "'d":return a+"d";case "'m":return a+"m";
    case "'re":return a+"ɹ";case "'ll":return a+"l";case "able":return a+"əbəl";case "less":return a+"ləs";
    case "ful":return a+"fəl";case "ness":return a+"nəs";case "ment":return a+"mənt";
    }
  }
  if(w.length()>=7)for(int i=3;i<=w.length()-3;i++)if(dic.containsKey(w.substring(0,i))&&dic.containsKey(w.substring(i)))return dic.get(w.substring(0,i))+dic.get(w.substring(i));
  return letters(w);
 }
 static String startPh(String p){return p.replaceAll("[ˈˌː ]","");}
 static boolean vowel(String p){return p.length()>0&&vowels.indexOf(p.charAt(0))>=0;}
 static class Form{String p;int[] l,r;Form(int n){l=new int[n];r=new int[n];}}
 Form form(List<String> ws,boolean fast){
  int n=ws.size();String[] w=new String[n],ph=new String[n];
  for(int j=0;j<n;j++){w[j]=simple(ws.get(j));ph[j]=pronounce(w[j],ws.get(j));}
  for(int j=0;j<n;j++){
   String a=j==0?"":w[j-1],t=w[j],b=j+1==n||!mark(ws.get(j)).isEmpty()?"":w[j+1];
   boolean before=!b.isEmpty(),v=before&&vowel(startPh(ph[j+1]));
   String p=ph[j];
   switch(t){
    case "the":p=v?"ði":"ðə";break;case "an":p="ən";break;case "and":p=fast?"ən":"ənd";break;
    case "a":p=before?"ə":"ˈeɪ";break;case "to":if(before)p=v?"tu":"tə";break;
    case "at":if(before)p="ət";break;case "are":p=before&&fast?"ɚ":"ɑɹ";break;
    case "can":p=before&&fast&&!a.matches("the|a|this|that|garbage|trash|tin")?"kən":"kæn";break;
    case "your":p=fast?"jɚ":"jʊɹ";break;case "you":p=fast&&before?"ju":"juː";break;
    case "us":if(!ws.get(j).matches("US.*"))p=fast?"əs":"ʌs";break;
    case "them":p=fast?"ðəm":"ðɛm";break;case "her":p="hɚ";break;
    case "were":p=fast&&before?"wɚ":"wɜɹ";break;case "some":if(fast&&before)p="səm";break;
    case "have":if(a.matches("could|would|should|might|must|may"))p=fast?"əv":"həv";else if(b.equals("to"))p="hˈæf";else p="hæv";break;
    case "used":if(b.equals("to"))p="jˈuːs";break;
    case "use":p=a.matches("the|a|its|their|his|your|our|my|of")&&!b.matches("the|it|my")?"jˈuːs":"jˈuːz";break;
    case "close":p=a.matches("to|please|can|we|they|you|i|will|could|should")||b.matches("the|your|our|my|it")?"klˈoʊz":"klˈoʊs";break;
    case "live":p=b.matches("music|show|concert|event|stream|performance|video|broadcast")?"lˈaɪv":"lˈɪv";break;
    case "read":p=a.matches("have|had|just|already|never|i've|we've|he's|you've")||Arrays.asList(w).contains("yesterday")?"ɹˈɛd":"ɹˈiːd";break;
    case "wind":p=a.matches("to|will|please")?"wˈaɪnd":"wˈɪnd";break;
    case "record":p=a.matches("a|the|my|your|his|her|their|our|this")?"ɹˈɛkɚd":"ɹɪkˈɔɹd";break;
    case "minute":p="mˈɪnɪt";break;
   }
   ph[j]=p.isEmpty()?"ə":p;
  }
  boolean[] fuse=new boolean[n];
  if(fast)for(int i=0;i<n-1;i++){
   String a=ph[i],b=ph[i+1],as=startPh(a);
   if(!mark(ws.get(i)).isEmpty())continue;
   if(w[i+1].matches("you|your|you're")&&a.matches(".*[dt]$")&&b.startsWith("j")){
     ph[i]=a.substring(0,a.length()-1)+(a.endsWith("d")?"ʤ":"ʧ");
     ph[i+1]=w[i+1].equals("you")&&i+2<n&&w[i].matches("could|would|did|let|don't")?"ə":b.substring(1);
     fuse[i+1]=true;
   }else if(as.length()>1&&a.matches(".*[td]$")&&w[i+1].matches("it|a|at|of|about|an|again|away|us|are")&&vowels.indexOf(as.charAt(as.length()-2))>=0&&!w[i].matches("that|and|it"))ph[i]=a.substring(0,a.length()-1)+"ɾ";
  }
  Form f=new Form(n);StringBuilder sb=new StringBuilder();
  for(int i=0;i<n;i++){
   if(i>0&&!fuse[i])sb.append(' ');f.l[i]=sb.length();
   for(char c:ph[i].toCharArray())if(vocab[c]>=0)sb.append(c);
   if(sb.length()==f.l[i])throw new IllegalArgumentException("无法朗读符号，请检查原文。");
   f.r[i]=sb.length();sb.append(mark(ws.get(i)));
  }
  if(".?!,;:".indexOf(sb.charAt(sb.length()-1))<0)sb.append('.');
  f.p=sb.toString();return f;
 }
 static String join(List<String> words){return android.text.TextUtils.join(" ",words);}
 void add(List<List<String>> out,List<String> words){
  if(words.isEmpty())return;
  if(form(words,true).p.length()>340||form(words,false).p.length()>340){
   if(words.size()==1)throw new IllegalArgumentException("单个词或数字太长，请拆分。");
   int h=words.size()/2;add(out,words.subList(0,h));add(out,words.subList(h,words.size()));
  }else out.add(words);
 }
 List<List<String>> split(String t){
  String s=Normalizer.normalize(t,Normalizer.Form.NFKC).replace('‿',' ').replace('’','\'').replace('‘','\'').replace('”','"').replace('“','"').replace('‑','-').replace('‐','-').replaceAll("[ \\t]*[–—][ \\t]*",", ").replaceAll("[\\u3000-\\u30ff\\u3400-\\u9fff\\uf900-\\ufaff]+"," ").replaceAll("[\\u200b\\ufeff\\u00ad]","");
  s=Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
  s=s.replaceAll("(?m)^\\s*\\d+\\s*\\n(?=\\d\\d:\\d\\d:\\d\\d[,.])","").replaceAll("(?m)^[ \\t]*\\d\\d:\\d\\d:\\d\\d[,.][^\\n]*-->[^\\n]*","").replaceAll("\\[\\d{1,3}:\\d\\d[.:]\\d+\\]","");
  List<List<String>> parts=new ArrayList<>();
  for(String l:s.split("\\r?\\n")){
   ArrayList<String> words=new ArrayList<>();int len=0;
   String[] vals=l.trim().split("\\s+");
   for(int pos=0;pos<vals.length;pos++){String v=vals[pos];
    if(!v.matches(".*[A-Za-z0-9].*")&&!v.matches("[+=&]"))continue;
    if(v.length()>100)throw new IllegalArgumentException("单个词超过 100 字符，请去掉长网址。");
    words.add(v);len+=v.length()+1;
    String end=mark(v);
    if((v.equalsIgnoreCase("a.m.")||v.equalsIgnoreCase("p.m."))&&pos+1<vals.length&&Character.isUpperCase(vals[pos+1].charAt(0)))end=".";
    if(end.matches("[.?!]")||(end.matches("[,;:]")&&(len>67||words.size()>11))||words.size()>=23||len>148){
     add(parts,words);words=new ArrayList<>();len=0;
    }
   }
   add(parts,words);
  }
  if(parts.size()==0||parts.size()>2000)throw new IllegalArgumentException("每篇需要 1 至 2000 个英文句段。");
  return parts;
 }
 static void wavHeader(RandomAccessFile raf,long nums)throws Exception{
  int size=(int)(nums*2);
  ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
  h.put("RIFF".getBytes()).putInt(size+36).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(RATE).putInt(RATE*2).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(size);
  raf.seek(0);raf.write(h.array());
 }
 JSONObject speak(String text,String voice,File d,Progress cb)throws Exception{
  boolean fast=voice.equals("fast");List<List<String>> rows=split(text);JSONArray parts=new JSONArray();
  File tmp=new File(d,voice+".tmp.wav");long offset=0;
  try(RandomAccessFile raf=new RandomAccessFile(tmp,"rw")){
   raf.setLength(0);wavHeader(raf,0);
   int index=0;
   for(List<String> row:rows){
    index++;cb.set((double)(index-1)/rows.size(),"第 "+index+" / "+rows.size()+" 句");
    Form f=form(row,fast);int n=f.p.length();
    long[][] input=new long[1][n+2];for(int j=0;j<n;j++)input[0][j+1]=vocab[f.p.charAt(j)];
    int start=((fast?0:510)+n-1)*256;
    float[][] style={Arrays.copyOfRange(styles,start,start+256)};
    float[] x;long[] ds;
    try(OnnxTensor ids=OnnxTensor.createTensor(env,input);OnnxTensor st=OnnxTensor.createTensor(env,style);OnnxTensor speed=OnnxTensor.createTensor(env,new float[]{fast?1.01f:.85f})){
     Map<String,OnnxTensor> inputMap=new HashMap<>();inputMap.put("tokens",ids);inputMap.put("style",st);inputMap.put("speed",speed);
     try(OrtSession.Result result=sess.run(inputMap)){
       x=(float[])result.get(0).getValue();ds=(long[])result.get(1).getValue();
     }
    }
    if(ds.length!=n+2||x.length<2400)throw new IOException("模型输出无效。");
    long[] edges=new long[ds.length+1];for(int j=0;j<ds.length;j++)edges[j+1]=edges[j]+ds[j];
    double scale=(double)x.length/edges[ds.length];
    int lo=0,hi=x.length-1;
    while(lo<hi&&Math.abs(x[lo])<.0025)lo++;while(hi>lo&&Math.abs(x[hi])<.0025)hi--;
    if(hi-lo<100)throw new IOException("未能合成有效语音。");
    lo=Math.max(0,lo-1320);hi=Math.min(x.length,hi+2700);
    int samples=hi-lo+2200;
    double mean=0,sq=0,max=0;
    for(int j=lo;j<hi;j++)mean+=x[j];mean/=hi-lo;
    for(int j=lo;j<hi;j++){double v=x[j]-mean;max=Math.max(max,Math.abs(v));sq+=v*v;}
    double gain=32767*Math.min(.85/max,.091/Math.sqrt(sq/(hi-lo)));
    ByteBuffer pcm=ByteBuffer.allocate(samples*2).order(ByteOrder.LITTLE_ENDIAN);pcm.position(2000);
    for(int j=lo;j<hi;j++){
     double fade=Math.min(1,Math.min((j-lo)/96.0,(hi-j-1)/240.0));
     pcm.putShort((short)Math.round((x[j]-mean)*gain*fade));
    }
    raf.write(pcm.array());
    JSONArray times=new JSONArray();
    for(int k=0;k<row.size();k++){
     double a=Math.min(samples-1,Math.max(0,edges[f.l[k]+1]*scale-lo+1000));
     double b=Math.min(samples,Math.max(a+1,edges[f.r[k]+1]*scale-lo+1000));
     times.put(new JSONArray().put(row.get(k)).put((offset+a)/RATE).put((offset+b)/RATE));
    }
    JSONArray bars=new JSONArray();double[] levels=new double[96];double peak=.00001;
    int step=Math.max(1,samples/96);
    for(int section=0;section<96;section++){
     double energy=0;for(int q=0;q<step;q++){
      int ix=section*step+q-1000+lo;
      if(ix>=lo&&ix<hi){double val=x[ix]-mean;energy+=val*val;}
     }
     levels[section]=Math.sqrt(energy/step);peak=Math.max(peak,levels[section]);
    }
    for(double level:levels)bars.put(Math.max(3,(int)Math.round(100*Math.pow(level/peak,.65))));
    parts.put(new JSONObject().put("bars",bars).put("text",join(row)).put("start",(double)offset/RATE).put("end",(double)(offset+samples)/RATE).put("words",times));
    offset+=samples;
    if(index<rows.size()){
     String end=mark(row.get(row.size()-1));int wait=(int)Math.round(RATE*(end.matches("[.?!]")?(fast?.34:.49):end.matches("[,;:]")?.18:.24));
     raf.write(new byte[wait*2]);offset+=wait;
    }
   }
   wavHeader(raf,offset);
  }
  Files.move(tmp.toPath(),new File(d,voice+".wav").toPath(),StandardCopyOption.REPLACE_EXISTING);
  return new JSONObject().put("audio",voice+".wav").put("duration",(double)offset/RATE).put("video",false).put("parts",parts);
 }
}
