import com.android.apksig.ApkVerifier;
import java.io.File;
import java.security.cert.X509Certificate;

public class Verify {
  public static void main(String[] args) throws Exception {
    ApkVerifier.Result r =
        new ApkVerifier.Builder(new File(args[0]))
            .setMinCheckedPlatformVersion(15)
            .setMaxCheckedPlatformVersion(34)
            .build()
            .verify();
    System.out.println(
        "verified="
            + r.isVerified()
            + " v1="
            + r.isVerifiedUsingV1Scheme()
            + " v2="
            + r.isVerifiedUsingV2Scheme()
            + " v3="
            + r.isVerifiedUsingV3Scheme());
    System.out.println("errors=" + r.getErrors());
    System.out.println("warnings=" + r.getWarnings());
    for (X509Certificate c : r.getSignerCertificates())
      System.out.println(
          "cert SHA256="
              + java.util.HexFormat.of()
                  .formatHex(
                      java.security.MessageDigest.getInstance("SHA-256").digest(c.getEncoded()))
              + " subject="
              + c.getSubjectX500Principal());
    if (!r.isVerified()) System.exit(1);
  }
}
