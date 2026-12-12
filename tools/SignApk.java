import java.util.*;
import java.security.*;
import java.io.*;
import com.android.apksig.*;
// Usage: java -cp sign.jar:. SignApk in.apk out.apk keystore.p12 alias (PENPROBE_SIGN_PASS in environment)
public class SignApk {
 public static void main(String[] a) throws Exception {
  String password=System.getenv("PENPROBE_SIGN_PASS");
  if(password==null||password.isEmpty())throw new IllegalArgumentException("PENPROBE_SIGN_PASS is required");
  KeyStore s=KeyStore.getInstance("PKCS12");char[] p=password.toCharArray();
  try(FileInputStream in=new FileInputStream(a[2])){s.load(in,p);}
  var c=new ApkSigner.SignerConfig.Builder(a[3],(PrivateKey)s.getKey(a[3],p),List.of((java.security.cert.X509Certificate)s.getCertificate(a[3]))).build();
  File out=new File(a[1]);
  new ApkSigner.Builder(List.of(c)).setInputApk(new File(a[0])).setOutputApk(out).setV4SigningEnabled(false).build().sign();
  var v=new ApkVerifier.Builder(out).build().verify();
  System.out.println("verified="+v.isVerified()+" errors="+v.getErrors()+" warnings="+v.getWarnings());
  if(!v.isVerified())System.exit(1);
 }
}
