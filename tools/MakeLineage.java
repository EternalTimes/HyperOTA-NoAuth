import com.android.apksig.SigningCertificateLineage;
import com.android.apksig.SigningCertificateLineage.SignerConfig;

import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

/**
 * 生成只含单个签名证书的 SigningCertificateLineage。
 * V3.2 混合签名要求两个签名者各自携带血统，且末位证书必须是签名者自身。
 *
 * 用法：
 *   javac -cp apksigner.jar -d classes tools/MakeLineage.java
 *   java -cp "apksigner.jar;classes" MakeLineage <keystore> <alias> <out-lineage>
 * 口令取自环境变量 HYPEROTA_KS_PASS。
 */
public class MakeLineage {
    public static void main(String[] args) throws Exception {
        String ksPath = args[0];
        String alias = args[1];
        String outPath = args[2];
        char[] pass = System.getenv("HYPEROTA_KS_PASS").toCharArray();

        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (FileInputStream in = new FileInputStream(ksPath)) {
            ks.load(in, pass);
        }
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

        SignerConfig signerConfig = new SignerConfig.Builder(key, cert).build();
        SigningCertificateLineage lineage = new SigningCertificateLineage.Builder(signerConfig).build();
        lineage.writeToFile(new File(outPath));
        System.out.println("wrote " + outPath + " size=" + lineage.size());
    }
}
