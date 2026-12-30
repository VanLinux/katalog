package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

/** Desktop local metadata + content-addressed photos. An OS file lock prevents simultaneous writers. */
final class DesktopStore implements AutoCloseable {
    static final String[] COMMON={"Título","Autor / artista","Identificador (ISBN / ISSN / EAN / UPC)","Editorial / sello","Edición","Año","Idioma","Género","Serie","Número / tomo","Total de tomos","Estado","Conservación","Ubicación","Fecha de adquisición","Precio","Moneda","Valor estimado","Ejemplares","Lugar de compra","Etiquetas","Calificación","Estado de lectura","Prestado a","Fecha de préstamo","Notas"};
    static final String[] STATES={"En colección","Deseado","Reservado","Prestado","Vendido","Sin confirmar"};
    final Path dir,photos,file;final String device;final FileChannel channel;final FileLock lock;JSONObject data;
    DesktopStore(Path dir)throws Exception{
        this.dir=dir;photos=dir.resolve("photos");file=dir.resolve("catalog.json");Files.createDirectories(photos);channel=FileChannel.open(dir.resolve("catalog.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);FileLock got=null;
        try{got=channel.tryLock();if(got==null)throw new IOException("Katalog ya está abierto en otra ventana");lock=got;
            Path dev=dir.resolve("device-id");if(Files.exists(dev))device=Files.readString(dev).trim();else{device=UUID.randomUUID().toString();atomic(dev,device.getBytes(StandardCharsets.UTF_8));}
            if(!device.matches("[a-zA-Z0-9-]{1,80}"))throw new IOException("Identidad de dispositivo inválida");
            data=Files.exists(file)?new JSONObject(new String(readLimited(file,PortableArchive.MAX_MANIFEST),StandardCharsets.UTF_8)):initial();
            SyncEngine.reconcile(data,device);SyncEngine.validate(data);verifyPhotos(data);
            if(!data.getJSONObject("categories").has(CollectionTypes.DIGITAL)){JSONObject n=SyncEngine.copy(data);n.getJSONObject("categories").put(CollectionTypes.DIGITAL,CollectionTypes.digital());commit(n);}
            else if(!Files.exists(file))atomic(file,data.toString().getBytes(StandardCharsets.UTF_8));
        }catch(Exception e){if(got!=null)got.release();channel.close();throw e;}
    }
    static Path location(){String os=System.getProperty("os.name").toLowerCase(Locale.ROOT),home=System.getProperty("user.home"),value=os.contains("win")?System.getenv("LOCALAPPDATA"):System.getenv("XDG_DATA_HOME");return value!=null&&!value.isBlank()?Path.of(value,"katalog-desktop"):Path.of(home,".local","share","katalog-desktop");}
    static JSONObject initial(){JSONObject c=new JSONObject();c.put(CollectionTypes.DIGITAL,CollectionTypes.digital()).put("Libros",new JSONArray(List.of("ISBN-10","ISBN-13","Páginas","Encuadernación","Traductor"))).put("Cómics",new JSONArray(List.of("Guionista","Dibujante","Universo","Variante de portada","Volumen"))).put("Mangas",new JSONArray(List.of("Mangaka","ISBN-13","Traductor","Volumen"))).put("Revistas",new JSONArray(List.of("ISSN","Periodicidad","Volumen","Fecha de publicación"))).put("CD",new JSONArray(List.of("Número de catálogo","Pistas","Duración","País"))).put("Vinilos",new JSONArray(List.of("Número de catálogo","Prensado","RPM","Diámetro","Matriz","País"))).put("Cassettes",new JSONArray(List.of("Número de catálogo","Tipo de cinta","Duración","País"))).put("Películas",new JSONArray(List.of("Director","Formato","Región","Duración"))).put("Videojuegos",new JSONArray(List.of("Plataforma","Desarrollador","Formato","Región")));return new JSONObject().put("schema",1).put("categories",c).put("categoryRules",new JSONObject()).put("items",new JSONArray());}
    static JSONObject item(String cat){return new JSONObject().put("id",UUID.randomUUID().toString()).put("category",cat).put("fields",new JSONObject().put("Estado","En colección").put("Moneda","MXN").put("Ejemplares","1")).put("photos",new JSONArray()).put("updatedAt",System.currentTimeMillis());}
    static String field(JSONObject o,String k){return o.getJSONObject("fields").optString(k);}
    List<JSONObject> list()throws Exception{return new ArrayList<>(SyncEngine.records(data).values());}
    static void atomic(Path target,byte[] contents)throws Exception{
        Path temp=Files.createTempFile(target.getParent(),".katalog-", ".tmp");try{
            try(FileChannel out=FileChannel.open(temp,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING)){java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(contents);while(b.hasRemaining())out.write(b);out.force(true);}
            try{Files.move(temp,target,ATOMIC_MOVE,REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,target,REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    static byte[] readLimited(Path p,int max)throws Exception{try(InputStream in=Files.newInputStream(p)){return PortableArchive.bytes(in,max);}}
    Path photo(String id)throws IOException{if(!SyncEngine.validHash(id))throw new IOException("Referencia inválida");return photos.resolve(id+".img");}
    byte[] raw(String id)throws Exception{byte[] b=readLimited(photo(id),PortableArchive.MAX_IMAGE);if(!id.equals(SyncEngine.sha(b)))throw new IOException("Fotografía dañada");return b;}
    String addPhoto(byte[] b)throws Exception{if(b.length>PortableArchive.MAX_IMAGE)throw new IOException("Foto supera 8 MiB");String id=SyncEngine.sha(b);storePhoto(id,b);return id;}
    void storePhoto(String id,byte[] bytes)throws Exception{if(!id.equals(SyncEngine.sha(bytes))||bytes.length>PortableArchive.MAX_IMAGE)throw new IOException("Foto inválida");Path p=photo(id);if(!Files.exists(p))atomic(p,bytes);else raw(id);}
    void verifyPhotos(JSONObject c)throws Exception{for(String id:PortableArchive.references(c))if(!Files.isRegularFile(photo(id)))throw new IOException("Falta una fotografía: "+id);}
    void commit(JSONObject next)throws Exception{SyncEngine.validate(next);verifyPhotos(next);byte[] raw=next.toString().getBytes(StandardCharsets.UTF_8);if(raw.length>PortableArchive.MAX_MANIFEST)throw new IOException("Metadatos demasiado grandes");
        if(Files.exists(file))atomic(dir.resolve("catalog.previous.json"),readLimited(file,PortableArchive.MAX_MANIFEST));atomic(file,raw);data=next;
    }
    void save(JSONObject item)throws Exception{CollectionTypes.validateRules(data,item);item=SyncEngine.copy(item);JSONObject n=SyncEngine.copy(data);JSONArray a=n.getJSONArray("items");boolean found=false;item.put("updatedAt",System.currentTimeMillis());for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("id").equals(item.getString("id"))){a.put(i,item);found=true;break;}if(!found)a.put(item);if(!n.getJSONObject("categories").has(item.getString("category")))n.getJSONObject("categories").put(item.getString("category"),new JSONArray());SyncEngine.reconcile(n,device);commit(n);}
    void delete(String id)throws Exception{JSONObject n=SyncEngine.copy(data);JSONArray items=n.getJSONArray("items");for(int i=0;i<items.length();i++)if(items.getJSONObject(i).getString("id").equals(id)){items.remove(i);break;}SyncEngine.reconcile(n,device);commit(n);}
    void category(String name)throws Exception{category(name,"");}
    void category(String name,String source)throws Exception{
        CollectionTypes.validateName(name);JSONObject n=SyncEngine.copy(data);if(n.getJSONObject("categories").has(name))throw new IOException("La categoría ya existe");
        n.getJSONObject("categories").put(name,CollectionTypes.templateFields(data,source));
        if(source!=null&&!source.isEmpty()){JSONObject rules=n.optJSONObject("categoryRules");if(rules==null){rules=new JSONObject();n.put("categoryRules",rules);}rules.put(name,CollectionTypes.typeRules(data,source));}commit(n);
    }
    JSONObject newItem(String cat)throws Exception{JSONObject o=item(cat),f=o.getJSONObject("fields"),rules=CollectionTypes.typeRules(data,cat);Iterator<String> keys=rules.keys();while(keys.hasNext()){String k=keys.next(),v=FieldRules.defaultValue(data,cat,k);if(!v.isEmpty()&&f.optString(k).isEmpty())f.put(k,v);}return o;}
    void configureCategory(String cat,JSONArray fields,JSONObject rules)throws Exception{
        JSONObject n=SyncEngine.copy(data);n.getJSONObject("categories").put(cat,fields);JSONObject all=n.optJSONObject("categoryRules");if(all==null){all=new JSONObject();n.put("categoryRules",all);}all.put(cat,rules);FieldRules.check(n);commit(n);
    }
    void applyGoodreads(List<JSONObject> changes,String base)throws Exception{
        if(!data.toString().equals(base))throw new IOException("El catálogo cambió; vuelve a comparar.");
        JSONObject n=SyncEngine.copy(data),cats=n.getJSONObject("categories");Map<String,JSONObject> records=SyncEngine.records(n);
        for(JSONObject o:changes){String cat=o.getString("category");if(!cats.has(cat))cats.put(cat,cat.equals(CollectionTypes.DIGITAL)?CollectionTypes.digital():new JSONArray());records.put(o.getString("id"),o);}
        n.put("items",new JSONArray(records.values()));SyncEngine.reconcile(n,device);commit(n);
    }
    void exportFile(Path target)throws Exception{Path temp=Files.createTempFile(target.toAbsolutePath().getParent(),".katalog-export-", ".tmp");try{try(OutputStream out=Files.newOutputStream(temp)){PortableArchive.write(data,out,this::raw);}try{Files.move(temp,target,ATOMIC_MOVE,REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,target,REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    void importFile(Path path,PortableArchive.Manifest m,SyncEngine.Plan plan,Map<String,SyncEngine.Choice> choices)throws Exception{
        if(!data.toString().equals(plan.base))throw new IOException("El catálogo cambió; vuelve a revisar.");JSONObject merged=plan.resolve(choices,device);Set<String> needed=PortableArchive.references(merged);
        try(InputStream in=Files.newInputStream(path)){PortableArchive.read(in,m,(id,b)->{if(needed.contains(id))storePhoto(id,b);});}commit(merged);
    }
    @Override public void close()throws IOException{lock.release();channel.close();}
}
