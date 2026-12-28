package com.vanlinux.katalog;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Catalog {
    static final int MAX_BYTES = 40 * 1024 * 1024;
    static final String[] COMMON = {"Título","Autor / artista","Identificador (ISBN / ISSN / EAN / UPC)","Editorial / sello","Edición","Año","Idioma","Género","Serie","Número / tomo","Total de tomos","Estado","Conservación","Ubicación","Fecha de adquisición","Precio","Moneda","Valor estimado","Ejemplares","Lugar de compra","Etiquetas","Calificación","Estado de lectura","Prestado a","Fecha de préstamo","Notas"};
    static final String[] STATES = {"En colección","Deseado","Reservado","Prestado","Vendido"};
    final AtomicFile file;
    JSONObject data;
    Catalog(Context context) throws Exception {
        file = new AtomicFile(new File(context.getFilesDir(),"catalog-v1.json"));
        if (file.getBaseFile().exists()) {
            try (InputStream in = file.openRead()) { data = checked(new JSONObject(read(in))); }
        } else data = initial();
    }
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
    void commit(JSONObject next) throws Exception {
        checked(next);
        byte[] bytes=next.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES) throw new IOException("El catálogo supera 40 MB. No se ha modificado.");
        FileOutputStream out=file.startWrite();
        try {out.write(bytes); file.finishWrite(out); data=next;}
        catch(Exception e){file.failWrite(out); throw e;}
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
        JSONObject next=copy(data); JSONArray a=next.getJSONArray("items"); boolean found=false;
        item.put("updatedAt",System.currentTimeMillis());
        for(int i=0;i<a.length();i++) if(a.getJSONObject(i).getString("id").equals(item.getString("id"))){a.put(i,item);found=true;break;}
        if(!found)a.put(item);
        commit(next);
    }
    void delete(String id)throws Exception{
        JSONObject next=copy(data);JSONArray a=next.getJSONArray("items");
        for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("id").equals(id)){a.remove(i);break;}
        commit(next);
    }
    void category(String name, String field)throws Exception {
        JSONObject next=copy(data);JSONObject c=next.getJSONObject("categories");
        if(!c.has(name))c.put(name,new JSONArray());
        if(field!=null&&!field.trim().isEmpty()){
            JSONArray a=c.getJSONArray(name); if(Arrays.asList(COMMON).contains(field))throw new IOException("El campo ya existe");
            for(int i=0;i<a.length();i++)if(a.getString(i).equals(field))throw new IOException("El campo ya existe");
            a.put(field);
        }commit(next);
    }
    static String read(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("Archivo demasiado grande (40 MB)");out.write(b,0,n);}
        return out.toString(StandardCharsets.UTF_8.name());
    }
    String csv() {
        List<List<String>> rows=new ArrayList<>();
        List<String> head=new ArrayList<>(Arrays.asList("id","category"));head.addAll(Arrays.asList(COMMON));
        // Preserve all per-item and template fields as normal CSV columns, plus full metadata.
        LinkedHashSet<String> custom=new LinkedHashSet<>();
        for(String cat:categories()){JSONArray f=cats().optJSONArray(cat);for(int i=0;i<f.length();i++)custom.add(f.optString(i));}
        for(JSONObject o:list())o.optJSONObject("fields").keys().forEachRemaining(custom::add);
        custom.removeAll(head);custom.removeAll(Arrays.asList("photos_json","category_fields_json","fields_json","updatedAt"));head.addAll(custom);
        head.addAll(Arrays.asList("fields_json","photos_json","category_fields_json","updatedAt"));rows.add(head);
        for(JSONObject o:list()){
            List<String> r=new ArrayList<>();
            for(String k:head) switch(k) {
                case "id":case "category":case "updatedAt":r.add(o.optString(k));break;
                case "fields_json":r.add(o.optJSONObject("fields").toString());break;
                case "photos_json":r.add(o.optJSONArray("photos").toString());break;
                case "category_fields_json":r.add(cats().optJSONArray(o.optString("category")).toString());break;
                default:r.add(field(o,k));
            }rows.add(r);
        }
        return Csv.write(rows);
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
        checked(incoming);JSONObject next=copy(data);JSONObject cats=next.getJSONObject("categories"), other=incoming.getJSONObject("categories");JSONArray items=next.getJSONArray("items"), add=incoming.getJSONArray("items");
        Iterator<String> keys=other.keys();
        while(keys.hasNext()){
            String cat=keys.next();LinkedHashSet<String> all=new LinkedHashSet<>();
            JSONArray a=cats.optJSONArray(cat),b=other.getJSONArray(cat);if(a!=null)for(int i=0;i<a.length();i++)all.add(a.getString(i));for(int i=0;i<b.length();i++)all.add(b.getString(i));cats.put(cat,new JSONArray(all));
        }
        Set<String> ids=new HashSet<>();for(int i=0;i<items.length();i++)ids.add(items.getJSONObject(i).getString("id"));
        int n=0;for(int i=0;i<add.length();i++){JSONObject o=add.getJSONObject(i);if(ids.add(o.getString("id"))){items.put(o);n++;}}
        commit(next);return n;
    }
    static String normalizedCode(String s){return s.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);}
    static Set<String> codes(JSONObject item){
        Set<String> result=new HashSet<>();
        for(String k:new String[]{"Identificador (ISBN / ISSN / EAN / UPC)","ISBN-10","ISBN-13","ISSN"}){
            String v=normalizedCode(field(item,k));if(!v.isEmpty())result.add(v);
        }return result;
    }
}
