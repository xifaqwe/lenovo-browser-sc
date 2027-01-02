import com.android.apksig.ApkSigner;
import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Signer {
  public static void main(String[] args) throws Exception {
    char[] pass = System.getenv("KEYSTORE_PASS").toCharArray();
    KeyStore ks = KeyStore.getInstance("PKCS12");
    try (FileInputStream in = new FileInputStream("key.p12")) {
      ks.load(in, pass);
    }
    PrivateKey key = (PrivateKey) ks.getKey("patch", pass);
    X509Certificate cert = (X509Certificate) ks.getCertificate("patch");
    List<X509Certificate> ca = new ArrayList<>();
    ca.add(cert);
    ApkSigner.SignerConfig config = new ApkSigner.SignerConfig.Builder("HANGZHI", key, ca).build();
    ApkSigner signer =
        new ApkSigner.Builder(Arrays.asList(config))
            .setMinSdkVersion(15)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(false)
            .setV4SigningEnabled(false)
            .setInputApk(new File(args[0]))
            .setOutputApk(new File(args[1]))
            .build();
    signer.sign();
    System.out.println("Signed v1+v2");
  }
}
