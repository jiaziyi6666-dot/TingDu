package study.tingdu.reader;

import android.content.res.AssetManager;
import android.content.res.AssetFileDescriptor;
import java.io.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One seekable audio asset. Never expose data before or after the requested recording. */
final class CourseAudio {
    private static final String DATA="course/audio.bin";
    private static final Pattern ROUTE=Pattern.compile("sound/([1-9][0-9]{0,3})([ab])\\.mp3");
    private final AssetManager assets;
    private final int[] offsets=new int[2001];

    CourseAudio(AssetManager assets)throws IOException {
        this.assets=assets;
        try(DataInputStream in=new DataInputStream(assets.open("course/index.bin"));
            AssetFileDescriptor data=assets.openFd(DATA)) {
            for(int i=0;i<2000;i++){
                int offset=in.readInt(),size=in.readInt();
                if(offset!=offsets[i]||size<1024||size>4*1024*1024||
                    (long)offset+size>data.getLength())throw new IOException("课程音频索引无效。");
                offsets[i+1]=offset+size;
            }
            if(in.read()!=-1||offsets[2000]!=data.getLength())throw new IOException("课程音频不完整。");
        }
    }

    void configure(android.media.MediaPlayer player,int index)throws IOException {
        if(index<0||index>=2000)throw new FileNotFoundException();
        try(AssetFileDescriptor data=assets.openFd(DATA)){
            player.setDataSource(data.getFileDescriptor(),data.getStartOffset()+offsets[index],offsets[index+1]-offsets[index]);
        }
    }

    InputStream open(String path)throws IOException {
        Matcher match=ROUTE.matcher(path);
        if(!match.matches())throw new FileNotFoundException();
        int idx=(Integer.parseInt(match.group(1))-1)*2+("b".equals(match.group(2))?1:0);
        if(idx<0||idx>=2000)throw new FileNotFoundException();
        InputStream input=assets.open(DATA,AssetManager.ACCESS_RANDOM);
        try{
            long left=offsets[idx];
            while(left>0) {
                long n=input.skip(left);
                if(n<=0)throw new EOFException();
                left-=n;
            }
            return new Segment(input,offsets[idx+1]-offsets[idx]);
        }catch(IOException e){input.close();throw e;}
    }

    static final class Segment extends FilterInputStream {
        int remaining;
        Segment(InputStream src,int length){super(src);remaining=length;}
        @Override public int available(){return remaining;}
        @Override public int read()throws IOException {
            if(remaining==0)return -1;
            int r=in.read();
            if(r<0)throw new EOFException();
            remaining--;return r;
        }
        @Override public int read(byte[] b,int off,int len)throws IOException {
            if(len==0)return 0;
            if(remaining==0)return -1;
            int n=in.read(b,off,Math.min(len,remaining));
            if(n<0)throw new EOFException();
            remaining-=n;return n;
        }
        @Override public long skip(long n)throws IOException {
            if(n<=0)return 0;
            long r=in.skip(Math.min(remaining,n));remaining-=r;return r;
        }
        @Override public boolean markSupported(){return false;}
        @Override public void reset()throws IOException{throw new IOException("Cannot reset clip");}
    }
}
