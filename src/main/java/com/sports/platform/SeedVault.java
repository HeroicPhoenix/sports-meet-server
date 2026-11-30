package com.sports.platform;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.SecureRandom;
import java.util.*;
@Component
public class SeedVault {
    private final byte[] key;
    private final SecureRandom random=new SecureRandom();
    @org.springframework.beans.factory.annotation.Autowired
    public SeedVault(@Value("${app.seed-encryption-key:}") String encodedKey) {
        if(encodedKey==null||encodedKey.isBlank())
            throw new IllegalStateException("SEED_ENCRYPTION_KEY is required; configure a Base64-encoded 32-byte key in the environment");
        byte[] decoded;
        try{decoded=Base64.getDecoder().decode(encodedKey.trim());}
        catch(IllegalArgumentException invalid){throw new IllegalStateException("SEED_ENCRYPTION_KEY must be valid Base64");}
        if(decoded.length!=32)throw new IllegalStateException("SEED_ENCRYPTION_KEY must decode to exactly 32 bytes");
        key=decoded;
    }
    public byte[] create(){byte[] b=new byte[32];random.nextBytes(b);return b;}
    public String encrypt(byte[] input){try{byte[] iv=new byte[12];random.nextBytes(iv);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));byte[] cipher=c.doFinal(input);byte[] out=new byte[iv.length+cipher.length];System.arraycopy(iv,0,out,0,12);System.arraycopy(cipher,0,out,12,cipher.length);return Base64.getEncoder().encodeToString(out);}catch(Exception e){throw new IllegalStateException(e);}}
    public byte[] decrypt(String input){try{byte[] b=Base64.getDecoder().decode(input);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(b,0,12)));return c.doFinal(Arrays.copyOfRange(b,12,b.length));}catch(Exception e){throw new IllegalStateException("Cannot decrypt game seed; restore the original SEED_ENCRYPTION_KEY",e);}}
}
