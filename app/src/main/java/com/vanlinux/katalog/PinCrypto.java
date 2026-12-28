package com.vanlinux.katalog;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/** PIN verifier. A device-only Keystore HMAC key protects the salted derived value. */
final class PinCrypto {
    static final int ITERATIONS=600000;
    static boolean valid(String pin){return pin!=null&&pin.matches("[0-9]{6,12}");}
    static byte[] salt(){byte[] salt=new byte[32];new SecureRandom().nextBytes(salt);return salt;}
    static byte[] verifier(String pin,byte[] salt,SecretKey pepper)throws Exception{
        if(!valid(pin)||salt.length!=32)throw new IllegalArgumentException("PIN o sal no válidos");
        char[] chars=pin.toCharArray();PBEKeySpec spec=new PBEKeySpec(chars,salt,ITERATIONS,256);byte[] derived=null;
        try{
            derived=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Mac hmac=Mac.getInstance("HmacSHA256");hmac.init(pepper);return hmac.doFinal(derived);
        }finally{spec.clearPassword();Arrays.fill(chars,'\0');if(derived!=null)Arrays.fill(derived,(byte)0);}
    }
    static boolean equal(byte[] a,byte[] b){return MessageDigest.isEqual(a,b);}
    static long delay(int failures){if(failures<5)return 0;return Math.min(900000L,30000L*(1L<<Math.min(5,failures-5)));}
}
