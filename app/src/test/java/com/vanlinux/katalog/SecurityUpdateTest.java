package com.vanlinux.katalog;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class SecurityUpdateTest {
    private static final class TestClock implements AppLock.Clock{
        long wall=1700000000000L,elapsed=100000L;
        public long wall(){return wall;}public long elapsed(){return elapsed;}
    }
    @Test public void pinVerificationPersistsAndRateLimitsAfterProcessRecreation()throws Exception{
        SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("security-test",Context.MODE_PRIVATE);prefs.edit().clear().commit();
        SecretKey key=new SecretKeySpec(new byte[32],"HmacSHA256");TestClock clock=new TestClock();
        AppLock a=new AppLock(prefs,create->key,clock);assertFalse(a.enabled());
        a.setPin("842916");assertTrue(a.enabled());assertFalse(prefs.getAll().toString().contains("842916"));assertTrue(a.verify("842916"));assertFalse(a.verify("12345"));
        prefs.edit().putInt("failures",4).commit();assertFalse(a.verify("123456"));assertEquals(30000,a.remaining());
        AppLock recreated=new AppLock(prefs,create->key,clock);assertTrue(recreated.enabled());assertFalse(recreated.verify("842916"));clock.wall+=9999999;assertEquals(30000,recreated.remaining());clock.elapsed+=30000;
        assertTrue(recreated.verify("842916"));assertEquals(0,recreated.remaining());
        recreated.biometric(true);assertTrue(recreated.biometric());recreated.timeoutSeconds(60);assertEquals(60,recreated.timeoutSeconds());recreated.disable();assertFalse(recreated.enabled());assertFalse(recreated.biometric());
    }
    @Test public void verifierDependsOnSaltAndSecret()throws Exception{
        SecretKey one=new SecretKeySpec(new byte[32],"HmacSHA256");byte[] other=new byte[32];other[0]=1;SecretKey two=new SecretKeySpec(other,"HmacSHA256");byte[] salt=PinCrypto.salt(),first=PinCrypto.verifier("123456",salt,one);
        assertTrue(PinCrypto.equal(first,PinCrypto.verifier("123456",salt,one)));assertFalse(PinCrypto.equal(first,PinCrypto.verifier("123456",salt,two)));assertFalse(PinCrypto.equal(first,PinCrypto.verifier("123456",PinCrypto.salt(),one)));
        assertFalse(PinCrypto.valid("12345"));assertFalse(PinCrypto.valid("12345a"));assertTrue(PinCrypto.valid("123456789012"));assertEquals(900000,PinCrypto.delay(1000));
    }
    @Test public void versionComparisonAndOnlySignedReleaseAssets()throws Exception{
        assertTrue(UpdateChecker.Version.parse("v0.10.0").compareTo(UpdateChecker.Version.parse("0.9.0"))>0);assertNull(UpdateChecker.Version.parse("v0.7.0-beta"));
        JSONArray releases=new JSONArray().put(release("v0.7.0",false,true)).put(release("v0.8.0",true,true)).put(release("v0.9.0",false,false));
        UpdateChecker.Candidate c=UpdateChecker.releases(releases);assertEquals("0.7.0",c.version.toString());assertTrue(c.signed);assertTrue(c.url.endsWith("/tag/v0.7.0"));assertTrue(UpdateChecker.apkUrl(c).endsWith("/download/v0.7.0/Katalog-0.7.0-signed.apk"));releases.put(release("v1.0.0",false,true).put("prerelease",true));assertEquals("0.7.0",UpdateChecker.releases(releases).version.toString());
    }
    private JSONObject release(String tag,boolean draft,boolean apk)throws Exception{return new JSONObject().put("tag_name",tag).put("draft",draft).put("prerelease",false).put("assets",new JSONArray().put(new JSONObject().put("name",apk?"Katalog-"+tag.substring(1)+"-signed.apk":"source.zip").put("size",100)));}
    @Test public void artifactsExcludeExpiredForkAndUnrelatedBranches()throws Exception{
        JSONArray items=new JSONArray().put(artifact("Katalog-0.7.0-debug",false,"main",1,1,42)).put(artifact("Katalog-0.9.0-debug",true,"main",1,1,43)).put(artifact("Katalog-0.10.0-debug",false,"other",1,1,44)).put(artifact("Katalog-0.11.0-debug",false,"main",1,2,45));
        UpdateChecker.Candidate c=UpdateChecker.artifacts(new JSONObject().put("artifacts",items));assertEquals("0.7.0",c.version.toString());assertFalse(c.signed);assertTrue(c.url.endsWith("/runs/42"));
    }
    private JSONObject artifact(String name,boolean expired,String branch,int repo,int head,long id)throws Exception{return new JSONObject().put("name",name).put("expired",expired).put("size_in_bytes",100).put("workflow_run",new JSONObject().put("id",id).put("head_branch",branch).put("repository_id",repo).put("head_repository_id",head));}
}
