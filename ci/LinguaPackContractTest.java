import com.postlain.kl7gpusystem.lingua.LinguaPackVerifier;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class LinguaPackContractTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("PLLANG signature contract");}
    public static void main(String[] args)throws Exception {
        KeyPair pair=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        byte[] catalog="{\"nav.home\":\"TRANG CHỦ\",\"emoji\":\"🎬\"}".getBytes(StandardCharsets.UTF_8);
        String checksum=LinguaPackVerifier.sha256(catalog);
        Signature signer=Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(LinguaPackVerifier.signingMessage("vi",1,checksum));
        String sig=Base64.getEncoder().encodeToString(signer.sign());
        String pub=Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        check(LinguaPackVerifier.verify("vi",1,catalog,checksum,sig,pub));
        check(!LinguaPackVerifier.verify("vi",2,catalog,checksum,sig,pub));
        check(!LinguaPackVerifier.verify("en",1,catalog,checksum,sig,pub));
        check(!LinguaPackVerifier.verify("vi",1,"{}".getBytes(StandardCharsets.UTF_8),checksum,sig,pub));
        check(!LinguaPackVerifier.verify("vi",1,catalog,checksum,"",pub));
        check(!LinguaPackVerifier.verify("vi",1,new byte[LinguaPackVerifier.MAX_BYTES+1],checksum,sig,pub));
        System.out.println("LINGUA SIGNED PACK CONTRACT PASS");
    }
}
