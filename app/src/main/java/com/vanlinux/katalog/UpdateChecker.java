package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit read-only check. No credentials, background requests or automatic installation. */
final class UpdateChecker {
    static final String RELEASES="https://github.com/VanLinux/katalog/releases";
    static final String ACTIONS="https://github.com/VanLinux/katalog/actions";
    static final String API="https://api.github.com/repos/VanLinux/katalog";
    static final class Version implements Comparable<Version>{
        final int major,minor,patch;Version(int a,int b,int c){major=a;minor=b;patch=c;}
        static Version parse(String input){
            if(input==null)return null;String s=input.startsWith("v")?input.substring(1):input;
            if(!s.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))return null;String[] a=s.split("\\.");return new Version(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]));
        }
        @Override public int compareTo(Version v){int n=Integer.compare(major,v.major);if(n!=0)return n;n=Integer.compare(minor,v.minor);return n==0?Integer.compare(patch,v.patch):n;}
        @Override public String toString(){return major+"."+minor+"."+patch;}
    }
    static final class Candidate{
        final Version version;final String url;final boolean signed;Candidate(Version v,String u,boolean s){version=v;url=u;signed=s;}
    }
    static String apkUrl(Candidate c){return c==null||!c.signed?null:RELEASES+"/download/"+c.url.substring(c.url.lastIndexOf('/')+1)+"/Katalog-"+c.version+"-signed.apk";}
    static final class Result{
        final Version installed;final Candidate release,debug;final String warning;
        Result(Version i,Candidate r,Candidate d,String w){installed=i;release=r;debug=d;warning=w;}
    }
    static Result check(String installed)throws Exception{
        Version v=Version.parse(installed);if(v==null)throw new IOException("Versión instalada no reconocida");
        Candidate release=null,debug=null;List<String> warnings=new ArrayList<>();
        try{release=releases(new JSONArray(get(API+"/releases?per_page=30")));}catch(Exception e){warnings.add("No se pudieron verificar Releases.");}
        try{debug=artifacts(new JSONObject(get(API+"/actions/artifacts?per_page=60")));}catch(Exception e){warnings.add("No se pudieron verificar los artefactos de prueba.");}
        if(warnings.size()==2)throw new IOException("No se pudo consultar GitHub. Comprueba tu conexión o abre el repositorio manualmente.");
        return new Result(v,release,debug,String.join(" ",warnings));
    }
    static Candidate releases(JSONArray all){
        Candidate best=null;
        for(int i=0;i<all.length();i++){JSONObject o=all.optJSONObject(i);if(o==null||o.optBoolean("draft")||o.optBoolean("prerelease"))continue;Version v=Version.parse(o.optString("tag_name"));if(v==null)continue;
            JSONArray assets=o.optJSONArray("assets");boolean apk=false;for(int j=0;assets!=null&&j<assets.length();j++){JSONObject a=assets.optJSONObject(j);if(a!=null&&a.optString("name").equalsIgnoreCase("Katalog-"+v+"-signed.apk")&&a.optLong("size")>0)apk=true;}
            if(!apk)continue;
            if(best==null||v.compareTo(best.version)>0)best=new Candidate(v,RELEASES+"/tag/"+o.optString("tag_name"),true);
        }return best;
    }
    static Candidate artifacts(JSONObject json){
        JSONArray all=json.optJSONArray("artifacts");Candidate best=null;
        for(int i=0;all!=null&&i<all.length();i++){JSONObject o=all.optJSONObject(i);if(o==null||o.optBoolean("expired")||o.optLong("size_in_bytes")<=0)continue;String name=o.optString("name");if(!name.matches("Katalog-[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}-debug"))continue;
            Version v=Version.parse(name.substring(8,name.length()-6));JSONObject run=o.optJSONObject("workflow_run");if(v==null||run==null||!"main".equals(run.optString("head_branch"))||run.optLong("id")<=0||run.optLong("repository_id")<=0||run.optLong("repository_id")!=run.optLong("head_repository_id"))continue;
            if(best==null||v.compareTo(best.version)>0)best=new Candidate(v,ACTIONS+"/runs/"+run.optLong("id"),false);
        }return best;
    }
    private static String get(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","Katalog-Android/1.0.0 (https://github.com/VanLinux/katalog)");c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");int status=c.getResponseCode();if(status!=200)throw new IOException("GitHub respondió HTTP "+status);
            try(InputStream in=c.getInputStream()){return new String(PhotoStore.bytes(in,2*1024*1024),StandardCharsets.UTF_8);}
        }finally{c.disconnect();}
    }
}
