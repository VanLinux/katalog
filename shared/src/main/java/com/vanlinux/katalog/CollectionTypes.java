package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/** Additive collections; no schema migration or deletion of existing fields. */
final class CollectionTypes {
    static final String DIGITAL="Libros digitales", LINK="Obra vinculada", FILE="Archivo local", EXTERNAL="Enlace digital";
    static final String PROGRESS="Progreso de lectura (%)", PAGES="Páginas leídas", START="Fecha de inicio de lectura", END="Fecha de finalización de lectura", REVIEW="Reseña personal";
    static final String[] READING={"Pendiente","En progreso","Terminado","Abandonado"};
    static final String[] READ_FIELDS={PROGRESS,PAGES,START,END,REVIEW,"Goodreads ID","Goodreads URL","Estanterías Goodreads","ASIN"};
    static final String[] DIGITAL_FIELDS={"ISBN-10","ISBN-13","Páginas","Formato","Plataforma","Tamaño del archivo",FILE,EXTERNAL,"Traductor"};
    static String normalizedCode(String s){return s.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);}
    static String field(JSONObject o,String k){JSONObject f=o.optJSONObject("fields");return f==null?"":f.optString(k);}
    static boolean readable(JSONObject o){return readable(o.optString("category"));}
    static boolean readable(String cat){return Arrays.asList("Libros",DIGITAL,"Cómics","Mangas","Revistas").contains(cat);}
    static JSONArray digital(){return new JSONArray(Arrays.asList(DIGITAL_FIELDS));}
    static void augmentFields(Set<String> keys,String cat){
        if(readable(cat)){keys.addAll(Arrays.asList(READ_FIELDS));keys.add(LINK);}
    }
    static String group(JSONObject item){String link=field(item,LINK).trim();return link.isEmpty()?item.optString("id"):link;}
    static List<JSONObject> related(JSONObject item,List<JSONObject> all){List<JSONObject> out=new ArrayList<>();for(JSONObject o:all)if(!o.optString("id").equals(item.optString("id"))&&group(o).equals(group(item)))out.add(o);return out;}
    static void validateReading(JSONObject item)throws IOException{
        if(!readable(item))return;
        try{
            String p=field(item,PROGRESS).trim(),pages=field(item,PAGES).trim(),total=field(item,"Páginas").trim(),rating=field(item,"Calificación").trim();
            if(!p.isEmpty()&&(Integer.parseInt(p)<0||Integer.parseInt(p)>100))throw new Exception("Progreso: 0 a 100");
            if(!pages.isEmpty()&&(Integer.parseInt(pages)<0||(!total.isEmpty()&&Integer.parseInt(pages)>Integer.parseInt(total))))throw new Exception("Páginas leídas fuera del intervalo");
            // Preserve legacy ratings (possibly descriptive or in another scale); Goodreads uses only integers 1–5.
            String a=field(item,START).trim(),b=field(item,END).trim();
            LocalDate start=a.isEmpty()?null:LocalDate.parse(a),end=b.isEmpty()?null:LocalDate.parse(b);
            if(start!=null&&end!=null&&end.isBefore(start))throw new Exception("La finalización es anterior al inicio");
        }catch(Exception e){throw new IOException("Revisa progreso, páginas y fechas de lectura (AAAA-MM-DD): "+e.getMessage());}
    }
    static void validateName(String name)throws IOException{if(name==null||name.trim().isEmpty()||name.length()>100||"Todas".equalsIgnoreCase(name)||name.matches(".*[\\p{Cntrl}].*"))throw new IOException("Nombre de categoría o campo no válido");}
    static JSONObject typeRules(JSONObject data,String cat)throws JSONException{
        JSONObject all=data.optJSONObject("categoryRules"),r=all==null?null:all.optJSONObject(cat);return r==null?new JSONObject():new JSONObject(r.toString());
    }
    static JSONArray templateFields(JSONObject data,String source)throws JSONException{return source==null||source.isEmpty()?new JSONArray():new JSONArray(data.getJSONObject("categories").getJSONArray(source).toString());}
    static void validateRules(JSONObject data,JSONObject item)throws Exception{
        JSONObject rules=typeRules(data,item.getString("category"));Iterator<String> k=rules.keys();
        while(k.hasNext()){String name=k.next();FieldRules.validate(rules.getJSONObject(name),name,field(item,name));}
        validateReading(item);
    }
}
