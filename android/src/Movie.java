package study.tingdu.reader;
import android.media.*;
import android.graphics.*;
import android.os.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import static study.tingdu.reader.Core.*;

class Movie {
 static final int WIDTH=1280,HEIGHT=720,SR=24000;
 static final int EOS=MediaCodec.BUFFER_FLAG_END_OF_STREAM,CFG=MediaCodec.BUFFER_FLAG_CODEC_CONFIG;
 static final int FLAG=MediaCodec.CONFIGURE_FLAG_ENCODE;
 static final String AVC="video/avc",AAC="audio/mp4a-latm";
 static final int INK=Color.rgb(17,56,73),GRAY=Color.rgb(83,114,105),TEAL=Color.rgb(8,121,108),CREAM=Color.rgb(246,247,241);
 static Paint paint(Typeface font,int color,float size){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);p.setTypeface(font);p.setTextSize(size);return p;}
 static void rect(Canvas c,Paint p,float x,float y,float r,float b,float rad,int color){p.setColor(color);c.drawRoundRect(x,y,r,b,rad,rad,p);}
 static void text(Canvas c,Paint p,String t,float x,float y,int col,Paint.Align align){
  p.setColor(col);p.setTextAlign(align);c.drawText(t,x,y-(p.descent()+p.ascent())*.5f,p);
 }
 static String clock(double sec){int s=(int)sec;return String.format(Locale.US,"%02d:%02d",s/60,s%60);}
 static class Poster {
  final Bitmap pic=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
  final Canvas c=new Canvas(pic);
  final Paint label=paint(Typeface.DEFAULT_BOLD,INK,22),number=paint(Typeface.MONOSPACE,TEAL,23),word=paint(Typeface.create("serif",Typeface.BOLD),INK,68),fill=new Paint(Paint.ANTI_ALIAS_FLAG);
  final int[] pix=new int[WIDTH*HEIGHT];final byte[] y=new byte[WIDTH*HEIGHT],u=new byte[WIDTH*HEIGHT/4],v=new byte[WIDTH*HEIGHT/4];
  JSONArray words;float[] xs,ys,ws;int n=0;
  void layout(JSONArray line)throws Exception{
   words=line;n=words.length();xs=new float[n];ys=new float[n];ws=new float[n];
   for(int sz=72;sz>=13;sz-=1){
    word.setTextSize(sz);float gap=Math.max(20,word.measureText(" ")+10);
    ArrayList<Float> widths=new ArrayList<>();float width=0;int row=0;boolean ok=true;
    for(int j=0;j<n;j++){
     float wd=ws[j]=word.measureText(words.getJSONArray(j).getString(0));
     if(wd>1100){ok=false;break;}
     if(width+gap+wd>1100&&width>0){widths.add(width);width=0;row++;}
     if(width>0)width+=gap;
     xs[j]=width;ys[j]=row;width+=wd;
    }
    widths.add(width);
    if(!ok||widths.size()*sz*1.56>414)continue;
    for(int j=0;j<n;j++){xs[j]+=(1280-widths.get((int)ys[j]))*.5f;ys[j]=352f+(ys[j]-row*.5f)*sz*1.56f;}
    return;
   }
   throw new IOException("有单词过长，无法排入视频。");
  }
  void draw(int s,int count,int active,int idx,int total,boolean fast,double a,double end)throws Exception{
    c.drawColor(CREAM);rect(c,fill,58,43,108,93,14,INK);
    float[] bars={6,14,21,11,5};
    for(int i=0;i<5;i++){float x=66+i*8;float b=bars[i]*.73f;rect(c,fill,x,68-b,x+4,68+b,2,Color.rgb(159,225,198));}
    text(c,label,"LISTEN   /   READ ALONG",125,68,INK,Paint.Align.LEFT);
    text(c,label,"AMERICAN ENGLISH     •     "+(fast?"FAST":"SLOW"),1218,68,TEAL,Paint.Align.RIGHT);
    rect(c,fill,60,123,1220,125,1,Color.rgb(197,214,210));
    float size=word.getTextSize();
    for(int j=0;j<n;j++){
     if(j==active)rect(c,fill,xs[j]-9,ys[j]-size*.68f,xs[j]+ws[j]+9,ys[j]+size*.73f,12,TEAL);
     text(c,word,words.getJSONArray(j).getString(0),xs[j],ys[j],j==active?Color.WHITE:j<active?GRAY:INK,Paint.Align.LEFT);
    }
    rect(c,fill,60,626,1220,633,4,Color.rgb(221,232,227));
    rect(c,fill,60,626,60+1160f*(idx+1)/total,633,4,TEAL);
    text(c,number,String.format(Locale.US,"%02d / %02d",s+1,count),60,663,TEAL,Paint.Align.LEFT);
    text(c,label,"WORD  "+(idx+1)+"  /  "+total,640,663,GRAY,Paint.Align.CENTER);
    text(c,number,clock(a)+" / "+clock(end),1220,663,INK,Paint.Align.RIGHT);
    pic.getPixels(pix,0,WIDTH,0,0,WIDTH,HEIGHT);
    int k=0;
    for(int iy=0;iy<HEIGHT;iy++)for(int ix=0;ix<WIDTH;ix++){
     int i=iy*WIDTH+ix,rgb=pix[i],r=(rgb>>>16)&255,g=(rgb>>>8)&255,b=rgb&255;
     y[i]=(byte)(((66*r+129*g+25*b+128)>>8)+16);
     if((iy&1)==0&&(ix&1)==0){u[k]=(byte)(((-38*r-74*g+112*b+128)>>8)+128);v[k]=(byte)(((112*r-94*g-18*b+128)>>8)+128);k++;}
    }
  }
  void plane(Image.Plane p,byte[] data,int w,int h){
    ByteBuffer b=p.getBuffer();int base=b.position(),step=p.getPixelStride(),row=p.getRowStride();
    if(step==1&&row==w){b.put(data);return;}
    for(int y=0;y<h;y++){
     if(step==1){b.position(base+y*row);b.put(data,y*w,w);}
     else for(int x=0;x<w;x++)b.put(base+y*row+x*step,data[y*w+x]);
    }
  }
  void copy(MediaCodec enc,int index)throws Exception{
    Image im=enc.getInputImage(index);
    if(im==null)throw new IOException("系统编码器缺少 YUV 图像支持。");
    Image.Plane[] p=im.getPlanes();plane(p[0],y,WIDTH,HEIGHT);plane(p[1],u,WIDTH/2,HEIGHT/2);plane(p[2],v,WIDTH/2,HEIGHT/2);
  }
 }
 static File decode(File src,File dst)throws Exception{
   MediaExtractor ex=new MediaExtractor();MediaCodec dec=null;
   try(OutputStream out=new BufferedOutputStream(new FileOutputStream(dst))){
    ex.setDataSource(src.getAbsolutePath());ex.selectTrack(0);
    MediaFormat fmt=ex.getTrackFormat(0);
    if(fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=SR||fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=1)throw new IOException("音频规格不一致。");
    dec=MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));dec.configure(fmt,null,null,0);dec.start();
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean eof=false,done=false;
    while(!done){
     if(!eof){
      int i=dec.dequeueInputBuffer(10000);
      if(i>=0){
       ByteBuffer b=dec.getInputBuffer(i);b.clear();int len=ex.readSampleData(b,0);
       if(len<0){dec.queueInputBuffer(i,0,0,0,EOS);eof=true;}
       else{dec.queueInputBuffer(i,0,len,Math.max(0,ex.getSampleTime()),0);ex.advance();}
      }
     }
     int j=dec.dequeueOutputBuffer(info,10000);
     if(j>=0){
      if(info.size>0){ByteBuffer b=dec.getOutputBuffer(j);b.position(info.offset);b.limit(info.offset+info.size);byte[] data=new byte[info.size];b.get(data);out.write(data);}
      done=(info.flags&EOS)!=0;dec.releaseOutputBuffer(j,false);
     }
    }
   }finally{
    if(dec!=null){try{dec.stop();}catch(Exception ignored){}dec.release();}
    ex.release();
   }
   return dst;
 }
 static void sound(File src,File target,Progress cb)throws Exception{
   final boolean wav=src.getName().endsWith(".wav");
   File pcm=wav?src:decode(src,new File(src.getParentFile(),"input.tmp.pcm"));
   MediaFormat fmt=MediaFormat.createAudioFormat(AAC,SR,1);fmt.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
   fmt.setInteger(MediaFormat.KEY_BIT_RATE,80000);fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8192);
   MediaCodec enc=MediaCodec.createEncoderByType(AAC);MediaMuxer mux=null;
   boolean muxing=false;
   try(RandomAccessFile in=new RandomAccessFile(pcm,"r")){
    in.seek(wav?44:0);
    mux=new MediaMuxer(target.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
    enc.configure(fmt,null,null,FLAG);enc.start();int track=-1;
    long samples=0;boolean eof=false,done=false;byte[] raw=new byte[4096];
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();int timeouts=0;
    while(!done){
     if(!eof){
      int i=enc.dequeueInputBuffer(10000);
      if(i>=0){
       ByteBuffer b=enc.getInputBuffer(i);b.clear();int n=in.read(raw,0,Math.min(raw.length,b.remaining()&~1));
       if(n<0){enc.queueInputBuffer(i,0,0,samples*1000000L/SR,EOS);eof=true;}
       else{b.put(raw,0,n);enc.queueInputBuffer(i,0,n,samples*1000000L/SR,0);samples+=n/2;}
       timeouts=0;
      }
     }
     int j=enc.dequeueOutputBuffer(info,eof?20000:1000);
     if(j==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=mux.addTrack(enc.getOutputFormat());mux.start();muxing=true;}
     else if(j>=0){
      if((info.flags&CFG)==0&&info.size>0&&track>=0&&info.presentationTimeUs>=0)mux.writeSampleData(track,enc.getOutputBuffer(j),info);
      done=(info.flags&EOS)!=0;enc.releaseOutputBuffer(j,false);timeouts=0;
     }else if(++timeouts>750)throw new IOException("音频编码等待超时。");
     if(samples%262144==0)cb.set(.06,"正在编码声音");
    }
   }finally{
    try{enc.stop();}catch(Exception ignored){}enc.release();
    if(mux!=null){try{if(muxing)mux.stop();}finally{mux.release();}}
    if(!wav)pcm.delete();
   }
 }
 static void create(File dir,String voice,JSONObject clip,Progress cb)throws Exception{
   File audio=new File(dir,clip.getString("audio")),track=new File(dir,"sound.tmp.aac"),output=new File(dir,"temp.mp4");
   cb.set(.02,"正在准备声音");sound(audio,track,cb);
   MediaFormat fmt=MediaFormat.createVideoFormat(AVC,WIDTH,HEIGHT);
   fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
   fmt.setInteger(MediaFormat.KEY_BIT_RATE,3600000);fmt.setInteger(MediaFormat.KEY_FRAME_RATE,25);
   fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
   if(Build.VERSION.SDK_INT>=29)fmt.setInteger(MediaFormat.KEY_MAX_B_FRAMES,0);
   JSONArray parts=clip.getJSONArray("parts");double duration=clip.getDouble("duration");
   long lastUs=(long)(duration*1000000);int total=0;
   for(int i=0;i<parts.length();i++)total+=parts.getJSONObject(i).getJSONArray("words").length();
   MediaCodec enc=MediaCodec.createEncoderByType(AVC);
   MediaMuxer mux=null;MediaExtractor au=new MediaExtractor();boolean started=false;
   Poster painter=new Poster();
   try{
     au.setDataSource(track.getAbsolutePath());au.selectTrack(0);
     MediaFormat af=au.getTrackFormat(0);
     enc.configure(fmt,null,null,FLAG);enc.start();
     mux=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
     int videoTrack=-1,audioTrack=-1;
     MediaCodec.BufferInfo info=new MediaCodec.BufferInfo(),ai=new MediaCodec.BufferInfo();
     ByteBuffer aac=ByteBuffer.allocateDirect(65536);
     int frame=0,seq=0,k=0,wordIndex=0,frameCount=Math.max(total,(int)Math.ceil(duration*25));boolean eof=false,done=false;
     long last=-1;int stalls=0;
     while(!done){
       if(!eof){
         int in=enc.dequeueInputBuffer(10000);
         if(in>=0){
           if(frame>=frameCount){
              enc.queueInputBuffer(in,0,0,Math.max(last+1,lastUs),EOS);eof=true;
           }else{
              long pts=40000L*frame;
              if(wordIndex<total){
               JSONArray words=parts.getJSONObject(seq).getJSONArray("words");
               double a=words.getJSONArray(k).getDouble(1);
               if(wordIndex==0||a*1000000<=pts+20000||(frameCount-frame)<=total-wordIndex){
                if(k==0)painter.layout(words);
                painter.draw(seq,parts.length(),k,wordIndex,total,voice.equals("fast"),a,duration);
                cb.set(.09+.9*(wordIndex+1)/total,"标记到第 "+(wordIndex+1)+" / "+total+" 个词");
                wordIndex++;
                if(++k==words.length()){k=0;seq++;}
               }
              }
              painter.copy(enc,in);
              enc.queueInputBuffer(in,0,WIDTH*HEIGHT*3/2,pts,0);last=pts;frame++;
           }
           stalls=0;
         }
       }
       int j=enc.dequeueOutputBuffer(info,eof?25000:1000);
       if(j==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){videoTrack=mux.addTrack(enc.getOutputFormat());audioTrack=mux.addTrack(af);mux.start();started=true;}
       else if(j>=0){
        if((info.flags&CFG)==0&&info.size>0&&started){
         while(au.getSampleTime()>=0&&au.getSampleTime()<=info.presentationTimeUs){
          aac.clear();int n=au.readSampleData(aac,0);if(n<0)break;
          ai.set(0,n,au.getSampleTime(),MediaCodec.BUFFER_FLAG_KEY_FRAME);mux.writeSampleData(audioTrack,aac,ai);au.advance();
         }
         mux.writeSampleData(videoTrack,enc.getOutputBuffer(j),info);
        }
        done=(info.flags&EOS)!=0;enc.releaseOutputBuffer(j,false);stalls=0;
       }else if(++stalls>800)throw new IOException("设备视频编码超时。");
     }
     if(!started)throw new IOException("设备未能启动视频编码。");
     while(au.getSampleTime()>=0&&au.getSampleTime()<lastUs){
       aac.clear();int n=au.readSampleData(aac,0);if(n<0)break;
       ai.set(0,n,au.getSampleTime(),MediaCodec.BUFFER_FLAG_KEY_FRAME);mux.writeSampleData(audioTrack,aac,ai);au.advance();
     }
     MediaCodec.BufferInfo end=new MediaCodec.BufferInfo();end.set(0,0,lastUs,EOS);mux.writeSampleData(videoTrack,ByteBuffer.allocateDirect(1),end);
   }finally{
     try{enc.stop();}catch(Exception ignore){}enc.release();au.release();painter.pic.recycle();track.delete();
     if(mux!=null){try{if(started)mux.stop();}finally{mux.release();}}
   }
   Files.move(output.toPath(),new File(dir,voice+".mp4").toPath(),StandardCopyOption.REPLACE_EXISTING);
 }
}
