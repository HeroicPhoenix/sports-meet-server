package com.sports.platform;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SeedVaultTest {
    @Test void sameEnvironmentKeyCanDecryptAfterRestart() {
        byte[] key=new byte[32];new java.security.SecureRandom().nextBytes(key);
        String encoded=Base64.getEncoder().encodeToString(key);
        SeedVault vault=new SeedVault(encoded);
        byte[] seed=vault.create();String ciphertext=vault.encrypt(seed);
        assertArrayEquals(seed,new SeedVault(encoded).decrypt(ciphertext));
    }
    @Test void missingKeyMustFailRatherThanGenerateOne() {
        for(String key:Arrays.asList(null,"","  "))
            assertThrows(IllegalStateException.class,()->new SeedVault(key));
    }
    @Test void invalidKeyMustFailRatherThanGenerateAnotherKey() {
        for(String key:List.of("not-base64!",Base64.getEncoder().encodeToString(new byte[16])))
            assertThrows(IllegalStateException.class,()->new SeedVault(key));
    }
    @Test void differentKeyCannotDecryptExistingSeed() {
        byte[] first=new byte[32],second=new byte[32];second[0]=1;
        SeedVault original=new SeedVault(Base64.getEncoder().encodeToString(first));
        SeedVault changed=new SeedVault(Base64.getEncoder().encodeToString(second));
        assertThrows(IllegalStateException.class,()->changed.decrypt(original.encrypt(original.create())));
    }
}
