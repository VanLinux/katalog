package com.vanlinux.katalog;

import android.content.*;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.io.IOException;

final class AppLock {
    private static final String ALIAS="katalog.pin.verifier.v1";
    interface KeyAccess {SecretKey key(boolean create)throws Exception;}
    interface Clock {long wall();long elapsed();}
    private final SharedPreferences prefs;
    private final KeyAccess keys;
    private final Clock clock;
    AppLock(Context context){this(context.getSharedPreferences("katalog-lock-v1",Context.MODE_PRIVATE),AppLock::keystoreKey,new Clock(){public long wall(){return System.currentTimeMillis();}public long elapsed(){return SystemClock.elapsedRealtime();}});}
    AppLock(SharedPreferences prefs,KeyAccess keys,Clock clock){this.prefs=prefs;this.keys=keys;this.clock=clock;}
    private static synchronized SecretKey keystoreKey(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS)){java.security.Key key=store.getKey(ALIAS,null);if(key instanceof SecretKey)return (SecretKey)key;throw new IOException("Clave de bloqueo no válida");}
        if(!create)throw new IOException("La clave de bloqueo no está disponible. Usa biometría si estaba habilitada o restaura un respaldo externo.");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY).setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build());
        return generator.generateKey();
    }
    boolean enabled(){return prefs.getBoolean("enabled",false)||prefs.contains("hash");}
    boolean biometric(){return enabled()&&prefs.getBoolean("biometric",false);}
    int timeoutSeconds(){int n=prefs.getInt("timeout",30);return n==0||n==30||n==60||n==300?n:30;}
    synchronized void timeoutSeconds(int seconds)throws IOException{if(seconds!=0&&seconds!=30&&seconds!=60&&seconds!=300)throw new IOException("Tiempo inválido");commit(prefs.edit().putInt("timeout",seconds));}
    synchronized void biometric(boolean on)throws IOException{if(!enabled())throw new IOException("Activa primero el PIN");commit(prefs.edit().putBoolean("biometric",on));}
    synchronized void setPin(String pin)throws Exception{
        if(!PinCrypto.valid(pin))throw new IOException("Usa entre 6 y 12 dígitos");
        boolean existing=enabled();byte[] salt=PinCrypto.salt(),hash=PinCrypto.verifier(pin,salt,keys.key(!existing));
        commit(reset(prefs.edit().putBoolean("enabled",true).putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("hash",Base64.encodeToString(hash,Base64.NO_WRAP))));
    }
    synchronized long remaining(){
        long delay=PinCrypto.delay(prefs.getInt("failures",0));if(delay==0)return 0;
        long wall=clock.wall(),elapsed=clock.elapsed(),lastElapsed=prefs.getLong("lastElapsed",0);
        long wallLeft=prefs.getLong("untilWall",0)-wall;
        long monoLeft=elapsed>=lastElapsed?prefs.getLong("untilElapsed",0)-elapsed:0;
        return Math.min(delay,Math.max(0,Math.max(wallLeft,monoLeft)));
    }
    synchronized boolean verify(String pin)throws Exception{
        if(!enabled())throw new IOException("Protección desactivada");
        if(remaining()>0)return false;
        if(!PinCrypto.valid(pin))return false;
        String s=prefs.getString("salt",""),h=prefs.getString("hash","");
        byte[] salt=Base64.decode(s,Base64.NO_WRAP),expected=Base64.decode(h,Base64.NO_WRAP);
        if(salt.length!=32||expected.length!=32)throw new IOException("El verificador de PIN no está disponible");
        byte[] actual=PinCrypto.verifier(pin,salt,keys.key(false));
        boolean ok=PinCrypto.equal(expected,actual);
        if(ok)commit(reset(prefs.edit()));
        else{
            int count=Math.min(1000,prefs.getInt("failures",0)+1);long delay=PinCrypto.delay(count),elapsed=clock.elapsed();
            commit(prefs.edit().putInt("failures",count).putLong("lastElapsed",elapsed).putLong("untilElapsed",elapsed+delay).putLong("untilWall",clock.wall()+delay));
        }
        return ok;
    }
    synchronized void biometricSuccess()throws IOException{if(!biometric())throw new IOException("Biometría no habilitada");commit(reset(prefs.edit()));}
    /** UI must authenticate current PIN before disabling or changing settings. */
    synchronized void disable()throws IOException{commit(prefs.edit().clear());}
    private static SharedPreferences.Editor reset(SharedPreferences.Editor e){return e.remove("failures").remove("lastElapsed").remove("untilElapsed").remove("untilWall");}
    private static void commit(SharedPreferences.Editor e)throws IOException{if(!e.commit())throw new IOException("No se pudo guardar la configuración de seguridad");}
}
