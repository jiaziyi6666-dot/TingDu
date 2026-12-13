import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;

/** Maintainer-only release signing. No keys are stored in the repository or artifacts. */
public class SignManifest {
    public static void main(String[] args) throws Exception {
        if (args.length!=2) throw new IllegalArgumentException("Expected keystore path and alias");
        String secret=System.getenv("TINGDU_SIGN_PASS");
        char[] password=secret==null?System.console().readPassword("Keystore password: "):secret.toCharArray();
        try {
            KeyStore store=KeyStore.getInstance(Path.of(args[0]).toFile(),password);
            byte[] in=System.in.readNBytes(49153);
            if(in.length<10||in.length>49152)throw new IllegalArgumentException("Manifest length");
            Signature signature=Signature.getInstance("SHA256withRSA");
            signature.initSign((java.security.PrivateKey)store.getKey(args[1],password));
            signature.update("TingDu signed release v1\n".getBytes(StandardCharsets.US_ASCII));
            signature.update(in);
            System.out.print(Base64.getEncoder().encodeToString(signature.sign()));
        } finally {Arrays.fill(password,'\0');}
    }
}
