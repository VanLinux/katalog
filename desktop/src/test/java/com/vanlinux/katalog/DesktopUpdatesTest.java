package com.vanlinux.katalog;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class DesktopUpdatesTest {
    private JSONObject release(String version,String asset,boolean prerelease,boolean draft)throws Exception{
        return new JSONObject().put("tag_name","v"+version).put("draft",draft).put("prerelease",prerelease).put("assets",new JSONArray().put(new JSONObject().put("name",asset).put("size",100)));
    }
    @Test public void selectsCorrectLinuxInstallFormat()throws Exception{
        JSONArray releases=new JSONArray().put(release("1.0.1","Katalog-1.0.1-Linux-x86_64.rpm",false,false)).put(release("1.0.1","Katalog-1.0.1-Linux-x64.bin",false,false));
        assertEquals("rpm",DesktopUpdates.distroFormat("ID=fedora\nID_LIKE=\"rhel fedora\""));
        assertEquals("deb",DesktopUpdates.distroFormat("ID=linuxmint\nID_LIKE=ubuntu debian"));
        assertEquals("bin",DesktopUpdates.distroFormat("ID=arch"));
        assertTrue(DesktopUpdates.select(releases,"Linux","amd64","rpm").asset.endsWith(".rpm"));
        assertTrue(DesktopUpdates.select(releases,"Linux","x86_64","bin").asset.endsWith(".bin"));
        assertNull(DesktopUpdates.select(releases,"Linux","aarch64","rpm"));
    }
    @Test public void onlySelectsStableCompatibleInstaller()throws Exception{
        JSONArray releases=new JSONArray().put(release("1.0.0","Katalog-1.0.0-Linux-amd64.deb",false,false)).put(release("1.1.0","Katalog-1.1.0-Linux-amd64.deb",true,false)).put(release("1.2.0","Katalog-1.2.0-Linux-amd64.deb",false,true)).put(release("1.3.0","Katalog-1.3.0-Windows-x64.msi",false,false));
        assertEquals("1.0.0",DesktopUpdates.select(releases,"Linux","amd64").version.toString());
        assertTrue(DesktopUpdates.select(releases,"Windows 11","amd64").download.endsWith("/download/v1.3.0/Katalog-1.3.0-Windows-x64.msi"));
        assertTrue(DesktopUpdates.Version.parse("1.10.0").compareTo(DesktopUpdates.Version.parse("1.9.9"))>0);
        assertNull(DesktopUpdates.select(releases,"Linux","aarch64"));
    }
}
