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
    static final String[] STATES = {"En colección","Deseado","Reservado","Prestado","Vendido","Sin confirmar"};
    final CatalogDb helper;
    final SQLiteDatabase db;
    final PhotoStore photos;
    final String device;
    JSONObject data;
    boolean migrated;
    Catalog(Context context) throws Exception {
        photos=new PhotoStore(context);
        helper=new CatalogDb(context);
        db=helper.getWritableDatabase();
        String stored=CatalogDb.metadata(db,"syncDevice");device=stored==null?UUID.randomUUID().toString():stored;if(stored==null)CatalogDb.putMetadata(db,"syncDevice",device);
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
                CatalogDb.putRules(db,FieldRules.rules(source));CatalogDb.markInitialized(db);db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        refresh();
        if(!cats().has(CollectionTypes.DIGITAL)){CatalogDb.putCategory(db,CollectionTypes.DIGITAL,CollectionTypes.digital());refresh();}
    }
    private JSONObject localize(JSONObject portable)throws Exception{return localize(portable,null);}
    private JSONObject localize(JSONObject portable,Set<String> created)throws Exception{
        JSONObject item=copy(portable);JSONArray incoming=item.getJSONArray("photos"),refs=new JSONArray();
        for(int i=0;i<incoming.length();i++)refs.put(photos.importBase64(incoming.getString(i),created));
        return item.put("photos",refs);
    }
    private void refresh() throws Exception{
        JSONObject next=checked(CatalogDb.load(db));SyncEngine.reconcile(next,device);CatalogDb.putMetadata(db,"sync",next.getJSONObject("sync").toString());data=next;
    }
    void applySync(JSONObject merged,String base)throws Exception{
        if(!data.toString().equals(base))throw new IOException("El catálogo cambió. Revisa la sincronización de nuevo.");
        checked(merged);SyncEngine.validate(merged);
        for(String id:PortableArchive.references(merged))if(!photos.exists(id))throw new IOException("Falta una fotografía");
        db.beginTransaction();try{
            JSONObject categories=merged.getJSONObject("categories");Iterator<String> k=categories.keys();while(k.hasNext()){String cat=k.next();CatalogDb.putCategory(db,cat,categories.getJSONArray(cat));}
            CatalogDb.putRules(db,FieldRules.rules(merged));db.delete("records",null,null);
            JSONArray items=merged.getJSONArray("items");for(int i=0;i<items.length();i++)CatalogDb.putRecord(db,items.getJSONObject(i));
            CatalogDb.putMetadata(db,"sync",merged.getJSONObject("sync").toString());db.setTransactionSuccessful();
        }finally{db.endTransaction();}refresh();
    }
    int cleanupPhotos(){
        Set<String> ids=new HashSet<>();for(JSONObject o:list()){JSONArray a=o.optJSONArray("photos");for(int i=0;i<a.length();i++)ids.add(a.optString(i));}
        return photos.clean(ids);
    }
    void close(){helper.close();}
    static JSONObject initial() throws JSONException {
        JSONObject c = new JSONObject();
        c.put("Libros", array("ISBN-10","ISBN-13","Páginas","Encuadernación","Traductor"));
        c.put(CollectionTypes.DIGITAL,CollectionTypes.digital());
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
        FieldRules.check(j);return j;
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
        CollectionTypes.validateReading(item);
        String cat=item.getString("category");JSONObject rules=FieldRules.rules(data).optJSONObject(cat);
        if(rules!=null){Iterator<String> k=rules.keys();while(k.hasNext()){String name=k.next();FieldRules.validate(rules.getJSONObject(name),name,field(item,name));}}
        JSONArray a=item.getJSONArray("photos");if(a.length()>12)throw new IOException("Máximo: 12 fotos");
        for(int i=0;i<a.length();i++)if(!photos.exists(a.getString(i)))throw new IOException("Falta una fotografía");
        item.put("updatedAt",System.currentTimeMillis());
        db.beginTransaction();
        try{CatalogDb.putRecord(db,item);db.setTransactionSuccessful();}finally{db.endTransaction();}
        refresh();
    }
    void configure(String cat,String key,JSONObject rule)throws Exception{
        FieldRules.validateRule(rule);JSONObject all=FieldRules.rules(data),fields=all.optJSONObject(cat);if(fields==null){fields=new JSONObject();all.put(cat,fields);}fields.put(key,rule);CatalogDb.putRules(db,all);refresh();
    }
    void reorder(String cat,int index,int direction)throws Exception{
        JSONArray a=cats().getJSONArray(cat);List<String> fields=new ArrayList<>();for(int i=0;i<a.length();i++)fields.add(a.getString(i));int next=index+direction;if(next<0||next>=fields.size())return;Collections.swap(fields,index,next);CatalogDb.putCategory(db,cat,new JSONArray(fields));refresh();
    }
    void updateMany(Set<String> ids,String key,String value)throws Exception{
        db.beginTransaction();try{for(JSONObject o:list())if(ids.contains(o.optString("id"))){JSONObject n=copy(o);FieldRules.validate(FieldRules.rule(data,n.optString("category"),key),key,value);n.getJSONObject("fields").put(key,value);n.put("updatedAt",System.currentTimeMillis());CatalogDb.putRecord(db,n);}db.setTransactionSuccessful();}finally{db.endTransaction();}refresh();
    }
    void delete(String id)throws Exception{
        db.delete("records","id=?",new String[]{id});refresh();
    }
    JSONObject newItem(String cat)throws Exception{
        JSONObject o=item(cat),f=o.getJSONObject("fields"),rules=CollectionTypes.typeRules(data,cat);
        Iterator<String> keys=rules.keys();while(keys.hasNext()){String k=keys.next(),v=FieldRules.defaultValue(data,cat,k);if(!v.isEmpty()&&f.optString(k).isEmpty())f.put(k,v);}
        return o;
    }
    void cloneCategory(String name,String source)throws Exception{
        CollectionTypes.validateName(name);if(cats().has(name))throw new IOException("La categoría ya existe");
        JSONArray fields=CollectionTypes.templateFields(data,source);JSONObject rules=FieldRules.rules(data);
        if(source!=null&&!source.isEmpty())rules.put(name,CollectionTypes.typeRules(data,source));
        db.beginTransaction();try{CatalogDb.putCategory(db,name,fields);CatalogDb.putRules(db,rules);db.setTransactionSuccessful();}finally{db.endTransaction();}refresh();
    }
    void applyGoodreads(List<JSONObject> changes,String base)throws Exception{
        if(!data.toString().equals(base))throw new IOException("El catálogo cambió; vuelve a comparar.");
        db.beginTransaction();try{
            for(JSONObject o:changes){String cat=o.getString("category");if(!cats().has(cat))CatalogDb.putCategory(db,cat,cat.equals(CollectionTypes.DIGITAL)?CollectionTypes.digital():new JSONArray());CatalogDb.putRecord(db,o);}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}refresh();
    }
    void category(String name, String field)throws Exception {
        CollectionTypes.validateName(name);if(field!=null)CollectionTypes.validateName(field);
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
    void writeCsv(Writer out) throws Exception {writeCsv(out,true);}
    void writeCsv(Writer out,boolean includePhotos) throws Exception {
        List<String> head=new ArrayList<>(Arrays.asList("id","category"));head.addAll(Arrays.asList(COMMON));
        // Preserve all per-item and template fields as normal CSV columns, plus full metadata.
        LinkedHashSet<String> custom=new LinkedHashSet<>();
        for(String cat:categories()){JSONArray f=cats().optJSONArray(cat);for(int i=0;i<f.length();i++)custom.add(f.optString(i));}
        for(JSONObject o:list())o.optJSONObject("fields").keys().forEachRemaining(custom::add);
        custom.removeAll(head);custom.removeAll(Arrays.asList("photos_json","category_fields_json","category_rules_json","fields_json","updatedAt"));head.addAll(custom);
        head.add("fields_json");if(includePhotos)head.add("photos_json");head.addAll(Arrays.asList("category_fields_json","category_rules_json","updatedAt"));out.write(Csv.write(Collections.singletonList(head)));
        for(JSONObject o:list()){
            List<String> r=new ArrayList<>();
            for(String k:head) switch(k) {
                case "id":case "category":case "updatedAt":r.add(o.optString(k));break;
                case "fields_json":r.add(o.optJSONObject("fields").toString());break;
                case "photos_json":{JSONArray a=o.optJSONArray("photos"),portable=new JSONArray();for(int i=0;i<a.length();i++)portable.put(photos.base64(a.getString(i)));r.add(portable.toString());break;}
                case "category_rules_json":{JSONObject rules=FieldRules.rules(data).optJSONObject(o.optString("category"));r.add(rules==null?"{}":rules.toString());break;}
                case "category_fields_json":r.add(cats().optJSONArray(o.optString("category")).toString());break;
                default:r.add(field(o,k));
            }out.write(Csv.write(Collections.singletonList(r)));
        }
        out.flush();
    }
    void writeJson(Writer out)throws Exception {
        out.write("{\"schema\":1,\"categories\":");out.write(cats().toString());out.write(",\"categoryRules\":");out.write(FieldRules.rules(data).toString());out.write(",\"items\":[");
        boolean first=true;for(JSONObject item:list()){
            if(!first)out.write(",");first=false;
            JSONObject metadata=copy(item);JSONArray refs=metadata.getJSONArray("photos");metadata.remove("photos");
            String raw=metadata.toString();out.write(raw.substring(0,raw.length()-1));out.write(",\"photos\":[");
            for(int i=0;i<refs.length();i++){if(i>0)out.write(",");out.write(JSONObject.quote(photos.base64(refs.getString(i))));}
            out.write("]}");
        }out.write("]}");out.flush();
    }
    static JSONObject fromCsv(String text)throws Exception{
        CsvImport.Source source=new CsvImport.Source(text);
        CsvImport.Parsed parsed=CsvImport.parse(source,source.defaults(),"Libros");
        if(parsed.invalid>0)throw new IOException(String.join("\n",parsed.errors));
        return parsed.catalog;
    }
    int merge(JSONObject incoming)throws Exception {
        ImportPlanner.Plan plan=ImportPlanner.build(incoming,list(),ImportPlanner.Mode.PRESERVE_COPIES);
        applyPlan(plan,false);return plan.added;
    }
    void applyPlan(ImportPlanner.Plan plan,boolean references)throws Exception{
        JSONObject incoming=checked(plan.incoming),cats=cats(),other=incoming.getJSONObject("categories");
        Set<String> created=new HashSet<>();
        boolean committed=false;
        try{
            db.beginTransaction();
            try{
                Iterator<String> keys=other.keys();
                while(keys.hasNext()){
                    String cat=keys.next();LinkedHashSet<String> all=new LinkedHashSet<>();
                    JSONArray a=cats.optJSONArray(cat),b=other.getJSONArray(cat);
                    if(a!=null)for(int i=0;i<a.length();i++)all.add(a.getString(i));for(int i=0;i<b.length();i++)all.add(b.getString(i));
                    CatalogDb.putCategory(db,cat,new JSONArray(all));
                }
                JSONObject rules=FieldRules.rules(data),incomingRules=FieldRules.rules(incoming);Iterator<String> rc=incomingRules.keys();
                while(rc.hasNext()){String cat=rc.next();JSONObject current=rules.optJSONObject(cat),otherRules=incomingRules.getJSONObject(cat);if(current==null){current=new JSONObject();rules.put(cat,current);}Iterator<String> keys2=otherRules.keys();while(keys2.hasNext()){String k=keys2.next();if(!current.has(k))current.put(k,otherRules.getJSONObject(k));}}
                CatalogDb.putRules(db,rules);
                for(ImportPlanner.Entry entry:plan.entries){
                    if(entry.action==ImportPlanner.Action.SKIP)continue;
                    JSONObject item=references?entry.item:localize(entry.item,created);
                    JSONArray refs=item.getJSONArray("photos");for(int i=0;i<refs.length();i++)if(!photos.exists(refs.getString(i)))throw new IOException("Falta una fotografía");
                    CatalogDb.putRecord(db,item);
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            committed=true;refresh();
        }finally{if(!committed)discardCreated(created);}
    }
    // Only remove files created by a failed import, and never a referenced file.
    void discardCreated(Set<String> created){
        for(String id:created){
            try(android.database.Cursor c=db.rawQuery("SELECT 1 FROM record_photos WHERE photo_id=? LIMIT 1",new String[]{id})){
                if(!c.moveToFirst())photos.discard(id);
            }
        }
    }
    static String normalizedCode(String s){return s.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);}
    static Set<String> codes(JSONObject item){
        Set<String> result=new HashSet<>();
        for(String k:new String[]{"Identificador (ISBN / ISSN / EAN / UPC)","ISBN-10","ISBN-13","ISSN"}){
            String v=normalizedCode(field(item,k));if(!v.isEmpty()){result.add(v);String canonical=Isbn.canonical(v);if(canonical!=null)result.add(canonical);}
        }return result;
    }
}
