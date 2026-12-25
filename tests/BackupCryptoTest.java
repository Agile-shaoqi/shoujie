import com.shoujie.app.BackupCrypto;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

public class BackupCryptoTest {
    public static void main(String[] args) throws Exception {
        byte[] plain = new byte[20000];
        for (int i = 0; i < plain.length; i++) plain[i] = (byte) (i * 31 + 7);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BackupCrypto.encrypt(new ByteArrayInputStream(plain), out, "correct horse battery staple");
        byte[] encrypted = out.toByteArray();
        if (Arrays.equals(plain, encrypted)) throw new AssertionError("ciphertext equals plaintext");
        ByteArrayOutputStream dec = new ByteArrayOutputStream();
        BackupCrypto.decrypt(new ByteArrayInputStream(encrypted), dec, "correct horse battery staple");
        if (!Arrays.equals(plain, dec.toByteArray())) throw new AssertionError("round trip mismatch");
        boolean rejected = false;
        try {
            BackupCrypto.decrypt(new ByteArrayInputStream(encrypted), new ByteArrayOutputStream(), "wrong");
        } catch (Exception e) {
            rejected = true;
        }
        if (!rejected) throw new AssertionError("wrong password accepted");
        System.out.println("BackupCryptoTest passed");
    }
}
