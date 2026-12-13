import com.android.apksig.ApkSignerEngine;
import com.android.apksig.DefaultApkSignerEngine;
import com.android.apksig.apk.ApkUtils;
import com.android.apksig.util.DataSources;
import com.android.apksig.util.DataSource;
import com.android.apksig.util.DataSinks;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.zip.*;

/**
 * Android SDK apksig does all signature generation. The archive is ordered so
 * sequential JAR readers can also authenticate every entry before installation.
 * Invoke through android/sign.ps1 with Android Build Tools 35.0.0.
 */
public final class SignApk {
    private static final List<String> FIRST = List.of(
        "META-INF/MANIFEST.MF", "META-INF/CERT.SF", "META-INF/CERT.RSA");
    private static final int MIN_SDK = 26;

    private static void inspect(ApkSignerEngine engine, String name, InputStream input) throws Exception {
        ApkSignerEngine.InspectJarEntryRequest req=engine.outputJarEntry(name);
        if(req==null)return;
        byte[] data=new byte[131072];
        for(int n;(n=input.read(data))!=-1;)req.getDataSink().consume(data,0,n);
        req.done();
    }

    private static void writeJar(DefaultApkSignerEngine engine, Path src, Path dest) throws Exception {
        try (ZipFile archive=new ZipFile(src.toFile())) {
            List<? extends ZipEntry> list=Collections.list(archive.entries());
            Set<String> names=new HashSet<>();
            for(ZipEntry entry:list) {
                String name=entry.getName();
                if(entry.isDirectory() || !names.add(name) || name.startsWith("META-INF/"))
                    throw new IOException("Expected a fresh unsigned APK, unexpected file "+name);
                try(InputStream in=archive.getInputStream(entry)){inspect(engine,name,in);}
            }
            ApkSignerEngine.OutputJarSignatureRequest jar=engine.outputJarEntries();
            Map<String,byte[]> headers=new HashMap<>();
            for(var entry:jar.getAdditionalJarEntries())headers.put(entry.getName(),entry.getData());
            if(!headers.keySet().equals(new HashSet<>(FIRST)))
                throw new IOException("Unexpected JAR signature metadata "+headers.keySet());
            try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(dest)))) {
                out.setLevel(5);
                for(String name:FIRST) {
                    byte[] bytes=headers.get(name);
                    inspect(engine,name,new ByteArrayInputStream(bytes));
                    out.putNextEntry(new ZipEntry(name));
                    out.write(bytes);out.closeEntry();
                }
                jar.done();
                for(ZipEntry original:list) {
                    ZipEntry copy=new ZipEntry(original.getName());
                    copy.setTime(original.getTime());
                    copy.setMethod(original.getMethod());
                    if(original.getMethod()==ZipEntry.STORED){
                        copy.setSize(original.getSize());
                        copy.setCompressedSize(original.getSize());
                        copy.setCrc(original.getCrc());
                    }
                    out.putNextEntry(copy);
                    try(InputStream in=archive.getInputStream(original)){in.transferTo(out);}
                    out.closeEntry();
                }
            }
        }
    }

    private static void signSections(DefaultApkSignerEngine engine,Path aligned,Path output) throws Exception {
        try(RandomAccessFile f=new RandomAccessFile(aligned.toFile(),"r");
            OutputStream out=new BufferedOutputStream(Files.newOutputStream(output))) {
            DataSource apk=DataSources.asDataSource(f);
            var sections=ApkUtils.findZipSections(apk);
            long dir=sections.getZipCentralDirectoryOffset();
            long end=sections.getZipEndOfCentralDirectoryOffset();
            if(dir+sections.getZipCentralDirectorySizeBytes()!=end)throw new IOException("Non-contiguous central directory");
            DataSource entries=apk.slice(0,dir);
            DataSource directory=apk.slice(dir,end-dir);
            ByteBuffer endRecord=sections.getZipEndOfCentralDirectory().duplicate().order(ByteOrder.LITTLE_ENDIAN);
            var req=engine.outputZipSections2(entries,directory,DataSources.asDataSource(endRecord.duplicate()));
            byte[] block=req.getApkSigningBlock();
            int pad=req.getPaddingSizeBeforeApkSigningBlock();
            var sink=DataSinks.asDataSink(out);
            entries.feed(0,entries.size(),sink);
            out.write(new byte[pad]);
            out.write(block);
            directory.feed(0,directory.size(),sink);
            ApkUtils.setZipEocdCentralDirectoryOffset(endRecord,dir+pad+block.length);
            sink.consume(endRecord);
            req.done();engine.outputDone();
        }
    }

    public static void checkStream(Path apk) throws Exception {
        int verified=0;
        try(JarInputStream in=new JarInputStream(new BufferedInputStream(Files.newInputStream(apk)),true)) {
            if(in.getManifest()==null)throw new GeneralSecurityException("Missing leading JAR manifest");
            for(JarEntry item;(item=in.getNextJarEntry())!=null;) {
                in.transferTo(OutputStream.nullOutputStream());
                if(FIRST.contains(item.getName()))continue;
                if(item.getCodeSigners()==null||item.getCodeSigners().length!=1)
                    throw new GeneralSecurityException("No stream signature for "+item.getName());
                ++verified;
            }
        }
        try(ZipFile z=new ZipFile(apk.toFile())) {
            if(verified!=z.size()-FIRST.size()||verified==0)
                throw new GeneralSecurityException("Stream and central directory disagree");
        }
        System.out.println("Sequential verification OK for "+verified+" payload entries.");
    }

    public static void main(String[] args) throws Exception {
        if(args.length==2&&args[0].equals("verify")){checkStream(Path.of(args[1]));return;}
        if(args.length!=5)throw new IllegalArgumentException("Expected unsigned apk, output, zipalign path, keystore, alias");
        Path src=Path.of(args[0]),dest=Path.of(args[1]);
        if(src.toAbsolutePath().equals(dest.toAbsolutePath()))throw new IOException("Choose a different destination");
        char[] password=Objects.requireNonNull(System.getenv("TINGDU_SIGN_PASS"),"No signing password").toCharArray();
        Path dir=Files.createTempDirectory(dest.toAbsolutePath().getParent(),"apk-");
        Path jar=dir.resolve("ordered.apk"),aligned=dir.resolve("aligned.apk"),signed=dir.resolve("signed.apk");
        try {
            KeyStore store=KeyStore.getInstance(Path.of(args[3]).toFile(),password);
            PrivateKey key=(PrivateKey)store.getKey(args[4],password);
            List<X509Certificate> chain=new ArrayList<>();
            for(var cert:store.getCertificateChain(args[4]))chain.add((X509Certificate)cert);
            var signer=new DefaultApkSignerEngine.SignerConfig.Builder("CERT",new com.android.apksig.KeyConfig.Jca(key),chain).build();
            try(DefaultApkSignerEngine engine=new DefaultApkSignerEngine.Builder(List.of(signer),MIN_SDK)
                .setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true)
                .setDebuggableApkPermitted(false).build()){
                writeJar(engine,src,jar);
                if(new ProcessBuilder(args[2],"-P","16","4",jar.toString(),aligned.toString())
                    .inheritIO().start().waitFor()!=0)throw new IOException("zipalign failed");
                signSections(engine,aligned,signed);
            }
            checkStream(signed);
            Files.move(signed,dest,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Arrays.fill(password,'\0');
            for(Path p:List.of(jar,aligned,signed,dir))Files.deleteIfExists(p);
        }
    }
}
