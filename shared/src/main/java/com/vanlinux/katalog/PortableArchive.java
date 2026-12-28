package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Strict portable archive I/O, used by both Android and desktop sync. */
public final class PortableArchive {
    static final int MAX_MANIFEST=64*1024*1024,MAX_IMAGE=8*1024*1024;
    static final long MAX_PAYLOAD=16L*1024*1024*1024;
    public interface Sink{void store(String id,byte[] bytes)throws Exception;}
    public interface Source{byte[] read(String id)throws Exception;}
    public static final class Manifest{public final JSONObject catalog;public final Set<String> refs;public final String fingerprint;
        Manifest(JSONObject c,Set<String> r,String f){catalog=c;refs=r;fingerprint=f;}}
    static byte[] bytes(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Archivo supera límite de tamaño");out.write(b,0,n);}return out.toByteArray();}
    public static Set<String> references(JSONObject data)throws Exception{
        SyncEngine.validate(data);Set<String> ids=new LinkedHashSet<>();for(JSONObject o:SyncEngine.records(data).values()){JSONArray a=o.getJSONArray("photos");for(int i=0;i<a.length();i++){ids.add(a.getString(i));if(ids.size()>100000)throw new IOException("Demasiadas fotos");}}return ids;
    }
    private static Manifest manifest(ZipInputStream zip)throws Exception{
        ZipEntry e=zip.getNextEntry();if(e==null||e.isDirectory()||!"manifest.json".equals(e.getName()))throw new IOException("Falta manifest.json");
        byte[] raw=bytes(zip,MAX_MANIFEST);zip.closeEntry();JSONObject wrapper=new JSONObject(new String(raw,StandardCharsets.UTF_8));
        if(!"katalog-backup".equals(wrapper.optString("format"))||wrapper.optInt("version")!=1)throw new IOException("Formato no compatible");
        JSONObject c=wrapper.getJSONObject("catalog");return new Manifest(c,references(c),SyncEngine.sha(raw));
    }
    public static Manifest inspect(InputStream in)throws Exception{try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in))){return manifest(zip);}}
    public static void read(InputStream in,Manifest expected,Sink sink)throws Exception{
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in))){Manifest m=manifest(zip);if(!m.fingerprint.equals(expected.fingerprint))throw new IOException("El archivo cambió después de la revisión");
            ZipEntry e;Set<String> seen=new HashSet<>();long total=0;
            while((e=zip.getNextEntry())!=null){String name=e.getName();if(e.isDirectory()||!name.matches("photos/[a-f0-9]{64}\\.img"))throw new IOException("Entrada de archivo inválida");String id=name.substring(7,71);if(!m.refs.contains(id)||!seen.add(id))throw new IOException("Foto inesperada o duplicada");
                byte[] image=bytes(zip,MAX_IMAGE);total+=image.length;if(total>MAX_PAYLOAD||!id.equals(SyncEngine.sha(image)))throw new IOException("Foto dañada o respaldo demasiado grande");sink.store(id,image);zip.closeEntry();}
            if(!seen.equals(m.refs))throw new IOException("Faltan fotografías");
        }
    }
    public static void write(JSONObject data,OutputStream out,Source source)throws Exception{
        Set<String> refs=references(data);byte[] manifest=new JSONObject().put("format","katalog-backup").put("version",1).put("createdAt",System.currentTimeMillis()).put("catalog",data).toString().getBytes(StandardCharsets.UTF_8);
        if(manifest.length>MAX_MANIFEST)throw new IOException("Manifiesto demasiado grande");long total=manifest.length;
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(manifest);zip.closeEntry();
            for(String id:refs){byte[] image=source.read(id);total+=image.length;if(image.length>MAX_IMAGE||total>MAX_PAYLOAD||!id.equals(SyncEngine.sha(image)))throw new IOException("Foto no válida");zip.putNextEntry(new ZipEntry("photos/"+id+".img"));zip.write(image);zip.closeEntry();}zip.finish();
        }
    }
}
