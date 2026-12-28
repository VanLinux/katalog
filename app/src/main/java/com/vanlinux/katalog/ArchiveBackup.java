package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Portable ZIP format: manifest.json first, then one immutable image per SHA-256.
 * No path from an archive is used as a filesystem path. */
final class ArchiveBackup {
    static final String FORMAT="katalog-backup";
    static final int MAX_MANIFEST=64*1024*1024;
    static final long MAX_PAYLOAD=16L*1024*1024*1024;
    static final int MAX_IMAGES=100_000;
    static final class Manifest {
        final JSONObject catalog;
        final Set<String> refs;
        final String fingerprint;
        Manifest(JSONObject catalog,Set<String> refs,String fingerprint){this.catalog=catalog;this.refs=refs;this.fingerprint=fingerprint;}
    }
    static boolean hasMagic(byte[] b,int n){return n>=4&&b[0]==0x50&&b[1]==0x4b&&b[2]==3&&b[3]==4;}
    private static Set<String> references(JSONObject metadata)throws Exception{
        Catalog.checked(metadata);
        Set<String> refs=new LinkedHashSet<>();JSONArray records=metadata.getJSONArray("items");
        for(int i=0;i<records.length();i++){JSONArray photos=records.getJSONObject(i).getJSONArray("photos");for(int j=0;j<photos.length();j++){
            String id=photos.getString(j);if(!PhotoStore.validId(id))throw new IOException("Referencia SHA-256 inválida en el archivo");
            refs.add(id);if(refs.size()>MAX_IMAGES)throw new IOException("Demasiadas fotografías en el respaldo");
        }}return refs;
    }
    static void write(Catalog catalog,OutputStream output)throws Exception{
        Set<String> refs=references(catalog.data);
        JSONObject manifest=new JSONObject().put("format",FORMAT).put("version",1).put("createdAt",System.currentTimeMillis()).put("catalog",catalog.data);
        byte[] bytes=manifest.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_MANIFEST)throw new IOException("Metadatos del respaldo demasiado grandes");
        long total=bytes.length;
        try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(output))){
            out.putNextEntry(new ZipEntry("manifest.json"));out.write(bytes);out.closeEntry();
            for(String id:refs){
                byte[] image=catalog.photos.raw(id);
                if(!id.equals(PhotoStore.sha256(image)))throw new IOException("Una fotografía no coincide con su referencia");
                total+=image.length;if(total>MAX_PAYLOAD)throw new IOException("El respaldo supera 16 GiB");
                out.putNextEntry(new ZipEntry("photos/"+id+".img"));out.write(image);out.closeEntry();
            }out.finish();
        }
    }
    static Manifest inspect(InputStream input)throws Exception{
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){return manifest(zip);}
    }
    private static Manifest manifest(ZipInputStream zip)throws Exception{
        ZipEntry entry=zip.getNextEntry();
        if(entry==null||entry.isDirectory()||!"manifest.json".equals(entry.getName()))throw new IOException("No es un respaldo Katalog: falta manifest.json inicial");
        byte[] bytes=PhotoStore.bytes(zip,MAX_MANIFEST);zip.closeEntry();
        JSONObject wrapper=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        if(!FORMAT.equals(wrapper.optString("format"))||wrapper.optInt("version")!=1)throw new IOException("Formato de respaldo no compatible");
        JSONObject metadata=wrapper.getJSONObject("catalog");return new Manifest(metadata,references(metadata),PhotoStore.sha256(bytes));
    }
    static void restore(Catalog catalog,Manifest expected,ImportPlanner.Plan plan,InputStream input)throws Exception{
        Set<String> needed=new HashSet<>(),created=new HashSet<>(),seen=new HashSet<>();
        for(ImportPlanner.Entry entry:plan.entries)if(entry.action!=ImportPlanner.Action.SKIP){
            JSONArray refs=entry.item.getJSONArray("photos");for(int i=0;i<refs.length();i++)needed.add(refs.getString(i));
        }
        boolean success=false;
        try{
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){
                Manifest actual=manifest(zip);
                if(!actual.fingerprint.equals(expected.fingerprint))throw new IOException("El respaldo cambió después de la vista previa");
                ZipEntry entry;long total=0;
                while((entry=zip.getNextEntry())!=null){
                    String name=entry.getName();
                    if(entry.isDirectory()||!name.matches("photos/[a-f0-9]{64}\\.img"))throw new IOException("Entrada de archivo no permitida: "+name);
                    String id=name.substring(7,71);
                    if(!actual.refs.contains(id)||!seen.add(id))throw new IOException("Fotografía desconocida o repetida en el respaldo");
                    byte[] bytes=PhotoStore.bytes(zip,PhotoStore.MAX_IMAGE);
                    total+=bytes.length;if(total>MAX_PAYLOAD)throw new IOException("El respaldo supera 16 GiB");
                    if(!id.equals(PhotoStore.sha256(bytes)))throw new IOException("Fotografía dañada: verificación SHA-256 incorrecta");
                    if(needed.contains(id))catalog.photos.store(bytes,created);
                    zip.closeEntry();
                }
                if(!seen.equals(actual.refs))throw new IOException("Respaldo incompleto: faltan fotografías");
            }
            catalog.applyPlan(plan,true);success=true;
        }finally{if(!success)catalog.discardCreated(created);}
    }
}
