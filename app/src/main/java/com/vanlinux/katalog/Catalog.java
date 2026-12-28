package com.vanlinux.katalog;

import android.content.Context;
import android.util.AtomicFile;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Catalog {
    static final int MAX_BYTES = 64 * 1024 * 1024;
    static final String[] COMMON = {"Título","Autor / artista","Identificador (ISBN / ISSN / EAN / UPC)","Editorial / sello","Edición","Año","Idioma","Género","Serie","Número / tomo","Total de tomos","Estado","Conservación","Ubicación","Fecha de adquisición","Precio","Moneda","Valor estimado","Ejemplares","Lugar de compra","Etiquetas","Calificación","Estado de lectura","Prestado a","Fecha de préstamo","Notas"};
    static final String[] STATES = {"En colección","Deseado","Reservado","Prestado","Vendido"};
    final CatalogDb helper;
    final SQLiteDatabase db;
    final PhotoStore photos;
    JSONObject data;
    boolean migrated;
    Catalog(Context context) throws Exception {
        photos=new PhotoStore(context);
        helper=new CatalogDb(context);
        db=helper.getWritableDatabase();
        if(!CatalogDb.initialized(db)){
            // Mark migration only after all records/categories and image references commit.
            // The old AtomicFile is deliberately kept intact.
            AtomicFile legacy=new AtomicFile(new File(context.getFilesDir(),"catalog-v1.json"));
            JSONObject source;
            try (InputStream in=legacy.openRead()){
                source=checked(new JSONObject(read(in)));migrated=true;
            }catch(FileNotFoundException e){if(legacy.getBaseFile().exists()||new File(legacy.getBaseFile().getPath()+".bak").exists())throw e;source=initial();}
            db.beginTransaction();
            try {
                JSONObject cats=source.getJSONObject("categories");Iterator<String> keys=cats.keys();
                while(keys.hasNext()){String name=keys.next();CatalogDb.putCategory(db,name,cats.getJSONArray(name));}
                JSONArray items=source.getJSONArray("items");
                for(int i=0;i<items.length();i++)CatalogDb.putRecord(db,localize(items.getJSONObject(i)));
                CatalogDb.markInitialized(db);db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        data=checked(CatalogDb.load(db));
    }
    private JSONObject localize(JSONObject portable)throws Exception{
        JSONObject item=copy(portable);JSONArray incoming=item.getJSONArray("photos"),refs=new JSONArray();
        for(int i=0;i<incoming.length();i++)refs.put(photos.importBase64(incoming.getString(i)));
        return item.put("photos",refs);
    }
    private void refresh() throws JSONException{data=checked(CatalogDb.load(db));}
    int cleanupPhotos(){
        Set<String> ids=new HashSet<>();for(JSONObject o:list()){JSONArray a=o.optJSONArray("photos");for(int i=0;i<a.length();i++)ids.add(a.optString(i));}
        return photos.clean(ids);
    }
    void close(){helper.close();}
    static JSONObject initial() throws JSONException {
        JSONObject c = new JSONObject();
        c.put("Libros", array("ISBN-10","ISBN-13","Páginas","Encuadernación","Traductor"));
        c.put("Cómics",array("Guionista","Dibujante","Universo","Variante de portada","Volumen"));
        c.put("Mangas",array("Mangaka","ISBN-13","Traductor","Volumen"));
        c.put("Revistas",array("ISSN","Periodicidad","Volumen","Fecha de publicación"));
        c.put("CD",array("Número de catálogo","Pistas","Duración","País"));
        c.put("Vinilos",array("Número de catálogo","Prensado","RPM","Diámetro","Matriz","País"));
        c.put("Cassettes",array("Número de catálogo","Tipo de cinta","Duración","País"));
        c.put("Películas",array("Director","Formato","Región","Duración"));
        c.put("Videojuegos",array("Plataforma","Desarrollador","Formato","Región"));
        return new JSONObject().put("schema",1).put("categories",c).put("items",new JSONArray());
    }
    static JSONArray array(String... ss) { JSONArray a=new JSONArray(); for(String s:ss) a.put(s); return a; }
    static JSONObject copy(JSONObject j) throws JSONException {return new JSONObject(j.toString());}
    static JSONObject checked(JSONObject j) throws JSONException {
        if(j.optInt("schema",-1)!=1) throw new JSONException("Versión de archivo no compatible");
        JSONObject cats=j.getJSONObject("categories"); JSONArray items=j.getJSONArray("items");
        Iterator<String> it=cats.keys();
        while(it.hasNext()) { String k=it.next(); if(k.trim().isEmpty()) throw new JSONException("Categoría vacía"); JSONArray fields=cats.getJSONArray(k); for(int i=0;i<fields.length();i++) if(!(fields.get(i) instanceof String)) throw new JSONException("Campo inválido"); }
        Set<String> ids=new HashSet<>();
        for(int i=0;i<items.length();i++) {
            JSONObject o=items.getJSONObject(i), f=o.getJSONObject("fields");
            if(o.optString("id").isEmpty()||!ids.add(o.optString("id"))||f.optString("Título").trim().isEmpty()||!cats.has(o.optString("category"))) throw new JSONException("Registro inválido o repetido");
            Iterator<String> fs=f.keys(); while(fs.hasNext()) if(!(f.get(fs.next()) instanceof String)) throw new JSONException("Valor de campo inválido");
            JSONArray pics=o.getJSONArray("photos"); if(pics.length()>12) throw new JSONException("Demasiadas fotografías");
            for(int p=0;p<pics.length();p++) if(!(pics.get(p) instanceof String)) throw new JSONException("Fotografía inválida");
        }
        return j;
    }
    JSONObject cats() {return data.optJSONObject("categories");}
    JSONArray items(){return data.optJSONArray("items");}
    static String field(JSONObject item,String k){JSONObject f=item.optJSONObject("fields");return f==null?"":f.optString(k);}
    static String title(JSONObject item){return field(item,"Título");}
    static JSONObject item(String cat) throws JSONException {
        return new JSONObject().put("id",UUID.randomUUID().toString()).put("category",cat).put("fields",new JSONObject().put("Estado","En colección").put("Moneda","MXN").put("Ejemplares","1")).put("photos",new JSONArray()).put("updatedAt",System.currentTimeMillis());
    }
    List<JSONObject> list(){List<JSONObject> l=new ArrayList<>(); for(int i=0;i<items().length();i++)l.add(items().optJSONObject(i));return l;}
    List<String> categories(){List<String> l=new ArrayList<>();cats().keys().forEachRemaining(l::add);return l;}
    void save(JSONObject item) throws Exception {
        if(title(item).trim().isEmpty()||!cats().has(item.getString("category")))throw new IOException("Registro inválido");
        JSONArray a=item.getJSONArray("photos");if(a.length()>12)throw new IOException("Máximo: 12 fotos");
        for(int i=0;i<a.length();i++)if(!photos.exists(a.getString(i)))throw new IOException("Falta una fotografía");
        item.put("updatedAt",System.currentTimeMillis());
        db.beginTransaction();
        try{CatalogDb.putRecord(db,item);db.setTransactionSuccessful();}finally{db.endTransaction();}
        refresh();
    }
    void delete(String id)throws Exception{
        db.delete("records","id=?",new String[]{id});refresh();
    }
    void category(String name, String field)throws Exception {
        JSONArray previous=cats().optJSONArray(name),a=previous==null?new JSONArray():new JSONArray(previous.toString());
        if(field!=null&&!field.trim().isEmpty()){
            if(Arrays.asList(COMMON).contains(field))throw new IOException("El campo ya existe");
            for(int i=0;i<a.length();i++)if(a.getString(i).equals(field))throw new IOException("El campo ya existe");
            a.put(field);
        }
        CatalogDb.putCategory(db,name,a);refresh();
    }
    static String read(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("El respaldo supera el límite actual de importación de 64 MiB");out.write(b,0,n);}
        return out.toString(StandardCharsets.UTF_8.name());
    }
    void writeCsv(Writer out) throws Exception {
        List<String> head=new ArrayList<>(Arrays.asList("id","category"));head.addAll(Arrays.asList(COMMON));
        // Preserve all per-item and template fields as normal CSV columns, plus full metadata.
        LinkedHashSet<String> custom=new LinkedHashSet<>();
        for(String cat:categories()){JSONArray f=cats().optJSONArray(cat);for(int i=0;i<f.length();i++)custom.add(f.optString(i));}
        for(JSONObject o:list())o.optJSONObject("fields").keys().forEachRemaining(custom::add);
        custom.removeAll(head);custom.removeAll(Arrays.asList("photos_json","category_fields_json","fields_json","updatedAt"));head.addAll(custom);
        head.addAll(Arrays.asList("fields_json","photos_json","category_fields_json","updatedAt"));out.write(Csv.write(Collections.singletonList(head)));
        for(JSONObject o:list()){
            List<String> r=new ArrayList<>();
            for(String k:head) switch(k) {
                case "id":case "category":case "updatedAt":r.add(o.optString(k));break;
                case "fields_json":r.add(o.optJSONObject("fields").toString());break;
                case "photos_json":{JSONArray a=o.optJSONArray("photos"),portable=new JSONArray();for(int i=0;i<a.length();i++)portable.put(photos.base64(a.getString(i)));r.add(portable.toString());break;}
                case "category_fields_json":r.add(cats().optJSONArray(o.optString("category")).toString());break;
                default:r.add(field(o,k));
            }out.write(Csv.write(Collections.singletonList(r)));
        }
        out.flush();
    }
    void writeJson(Writer out)throws Exception {
        out.write("{\"schema\":1,\"categories\":");out.write(cats().toString());out.write(",\"items\":[");
        boolean first=true;for(JSONObject item:list()){
            if(!first)out.write(",");first=false;
            JSONObject metadata=copy(item);JSONArray refs=metadata.getJSONArray("photos");metadata.remove("photos");
            String raw=metadata.toString();out.write(raw.substring(0,raw.length()-1));out.write(",\"photos\":[");
            for(int i=0;i<refs.length();i++){if(i>0)out.write(",");out.write(JSONObject.quote(photos.base64(refs.getString(i))));}
            out.write("]}");
        }out.write("]}");out.flush();
    }
    static JSONObject fromCsv(String text)throws Exception{
        List<List<String>> rows=Csv.parse(text);if(rows.isEmpty())throw new IOException("CSV vacío");
        List<String> head=rows.get(0); Set<String> seen=new HashSet<>(head);if(seen.size()!=head.size())throw new IOException("Columnas duplicadas");
        JSONObject result=initial();JSONArray items=result.getJSONArray("items");JSONObject cats=result.getJSONObject("categories");
        for(int i=1;i<rows.size();i++){
            List<String> vals=rows.get(i);if(vals.stream().allMatch(s -> s.trim().isEmpty()))continue;
            if(vals.size()!=head.size())throw new IOException("Fila "+(i+1)+": número de columnas incorrecto");
            Map<String,String> map=new LinkedHashMap<>();for(int k=0;k<head.size();k++)map.put(head.get(k).trim(),vals.get(k));
            String cat=map.getOrDefault("category",map.getOrDefault("Categoría","Libros")).trim();if(cat.isEmpty())cat="Libros";
            if(!cats.has(cat)) cats.put(cat,new JSONArray());
            if(!map.getOrDefault("category_fields_json","").isEmpty())cats.put(cat,new JSONArray(map.get("category_fields_json")));
            JSONObject o=item(cat), fields=o.getJSONObject("fields");
            if(!map.getOrDefault("id","").isEmpty())o.put("id",map.get("id"));
            if(!map.getOrDefault("fields_json","").isEmpty())fields=new JSONObject(map.get("fields_json"));
            for(Map.Entry<String,String> e:map.entrySet()){
                String k=e.getKey(); if(Arrays.asList("id","category","Categoría","photos_json","category_fields_json","fields_json","updatedAt").contains(k))continue;
                if(k.equalsIgnoreCase("title")||k.equalsIgnoreCase("titulo"))k="Título";
                else if(k.equalsIgnoreCase("author")||k.equalsIgnoreCase("autor"))k="Autor / artista";
                else if(k.equalsIgnoreCase("isbn"))k="Identificador (ISBN / ISSN / EAN / UPC)";
                if(!e.getValue().isEmpty()||fields.has(k)||Arrays.asList(COMMON).contains(k)) fields.put(k,e.getValue());
            }
            o.put("fields",fields);
            if(!map.getOrDefault("updatedAt","").isEmpty())o.put("updatedAt",Long.parseLong(map.get("updatedAt")));
            if(!map.getOrDefault("photos_json","").isEmpty())o.put("photos",new JSONArray(map.get("photos_json")));
            if(fields.optString("Título").trim().isEmpty())throw new IOException("Fila "+(i+1)+": falta título");
            items.put(o);
        }return checked(result);
    }
    int merge(JSONObject incoming)throws Exception {
        checked(incoming);JSONObject cats=cats(),other=incoming.getJSONObject("categories");JSONArray add=incoming.getJSONArray("items");
        Set<String> ids=new HashSet<>();for(JSONObject o:list())ids.add(o.optString("id"));
        int n=0;
        db.beginTransaction();
        try{
            Iterator<String> keys=other.keys();
            while(keys.hasNext()){
                String cat=keys.next();LinkedHashSet<String> all=new LinkedHashSet<>();
                JSONArray a=cats.optJSONArray(cat),b=other.getJSONArray(cat);
                if(a!=null)for(int i=0;i<a.length();i++)all.add(a.getString(i));for(int i=0;i<b.length();i++)all.add(b.getString(i));
                CatalogDb.putCategory(db,cat,new JSONArray(all));
            }
            for(int i=0;i<add.length();i++){
                JSONObject o=add.getJSONObject(i);if(ids.add(o.getString("id"))){CatalogDb.putRecord(db,localize(o));n++;}
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        refresh();return n;
    }
    static String normalizedCode(String s){return s.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);}
    static Set<String> codes(JSONObject item){
        Set<String> result=new HashSet<>();
        for(String k:new String[]{"Identificador (ISBN / ISSN / EAN / UPC)","ISBN-10","ISBN-13","ISSN"}){
            String v=normalizedCode(field(item,k));if(!v.isEmpty()){result.add(v);String canonical=Isbn.canonical(v);if(canonical!=null)result.add(canonical);}
        }return result;
    }
}
