package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Explicit stable release lookup. The OS installer, not this application,
 * replaces binaries; the catalogue stays outside the installation directory. */
final class DesktopUpdates {
    static final String VERSION=DesktopUpdates.class.getPackage().getImplementationVersion()==null?"1.0.0":DesktopUpdates.class.getPackage().getImplementationVersion(), RELEASES="https://github.com/VanLinux/katalog/releases";
    static final String API="https://api.github.com/repos/VanLinux/katalog/releases?per_page=30";
    static final class Version implements Comparable<Version>{
        final int a,b,c;
        Version(int a,int b,int c){this.a=a;this.b=b;this.c=c;}
        static Version parse(String s){if(s==null)return null;s=s.startsWith("v")?s.substring(1):s;if(!s.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))return null;String[] p=s.split("\\.");return new Version(Integer.parseInt(p[0]),Integer.parseInt(p[1]),Integer.parseInt(p[2]));}
        public int compareTo(Version o){int n=Integer.compare(a,o.a);if(n==0)n=Integer.compare(b,o.b);return n==0?Integer.compare(c,o.c):n;}
        public String toString(){return a+"."+b+"."+c;}
    }
    static final class Candidate{
        final Version version;final String release,download,asset;
        Candidate(Version version,String tag,String asset){this.version=version;this.asset=asset;release=RELEASES+"/tag/"+tag;download=RELEASES+"/download/"+tag+"/"+asset;}
    }
    static Candidate select(JSONArray releases,String os,String arch){
        boolean x64=arch.equalsIgnoreCase("amd64")||arch.equalsIgnoreCase("x86_64");
        String platform=os.toLowerCase(Locale.ROOT);Candidate best=null;
        for(int i=0;i<releases.length();i++){
            JSONObject r=releases.optJSONObject(i);if(r==null||r.optBoolean("draft")||r.optBoolean("prerelease"))continue;
            String tag=r.optString("tag_name");Version v=Version.parse(tag);if(v==null)continue;
            String asset=x64&&platform.contains("linux")?"Katalog-"+v+"-Linux-amd64.deb":x64&&platform.contains("win")?"Katalog-"+v+"-Windows-x64.msi":"KatalogDesktop-"+v+".jar";
            JSONArray assets=r.optJSONArray("assets");for(int j=0;assets!=null&&j<assets.length();j++){
                JSONObject item=assets.optJSONObject(j);if(item!=null&&asset.equals(item.optString("name"))&&item.optLong("size")>0&&(best==null||v.compareTo(best.version)>0))best=new Candidate(v,tag,asset);
            }
        }return best;
    }
    static Candidate check()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();try{
            c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","Katalog-Desktop/"+VERSION);c.setRequestProperty("Accept","application/vnd.github+json");
            int status=c.getResponseCode();if(status!=200)throw new IOException("GitHub respondió HTTP "+status);
            try(InputStream in=c.getInputStream()){return select(new JSONArray(new String(PortableArchive.bytes(in,2*1024*1024),StandardCharsets.UTF_8)),System.getProperty("os.name"),System.getProperty("os.arch"));}
        }finally{c.disconnect();}
    }
}
