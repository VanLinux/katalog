package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;

/** Column mapping and row-level validation for arbitrary UTF-8 CSV files. */
final class CsvImport {
    static final String IGNORE="";
    static final String[] SPECIAL={"id","category","updatedAt","fields_json","photos_json","category_fields_json","category_rules_json"};
    static final String ISBN="Identificador (ISBN / ISSN / EAN / UPC)";
    static final class Source {
        final List<List<String>> rows;
        final List<String> headers;
        Source(String raw)throws IOException{
            try{rows=Csv.parse(raw);}catch(IllegalArgumentException e){throw new IOException(e.getMessage(),e);}
            if(rows.isEmpty())throw new IOException("CSV vacío");
            headers=new ArrayList<>();Set<String> seen=new HashSet<>();
            if(rows.get(0).size()>256)throw new IOException("El importador admite hasta 256 columnas");
            for(String h:rows.get(0)){String clean=h.trim();if(clean.isEmpty()||!seen.add(clean.toLowerCase(Locale.ROOT)))throw new IOException("Cabecera vacía o duplicada: "+h);headers.add(clean);}
        }
        String example(int index){
            for(int i=1;i<Math.min(rows.size(),12);i++){List<String> row=rows.get(i);if(row.size()>index&&!row.get(index).trim().isEmpty()){String s=row.get(index).replaceAll("\\s+"," ");return s.length()>72?s.substring(0,72)+"…":s;}}
            return "Sin ejemplo";
        }
        List<String> defaults(){
            // Own exports carry exact technical headers and their field names must
            // never be remapped to aliases (e.g. Volumen vs Número / tomo).
            if(headers.contains("fields_json")&&headers.contains("id")&&headers.contains("category"))return new ArrayList<>(headers);
            List<String> m=new ArrayList<>();for(String h:headers)m.add(suggest(h));return m;
        }
    }
    static final class Parsed {
        final JSONObject catalog;
        final List<String> errors=new ArrayList<>();
        int invalid,blank;
        Parsed(JSONObject catalog){this.catalog=catalog;}
        void error(int row,String text){invalid++;if(errors.size()<15)errors.add("Fila "+row+": "+text);}
    }
    private static String key(String h){return Normalizer.normalize(h.trim().toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replaceAll("[\\s_/-]+","");}
    static String suggest(String header){
        String h=key(header);
        for(String s:SPECIAL)if(key(s).equals(h))return s;
        for(String s:Catalog.COMMON)if(key(s).equals(h))return s;
        switch(h){
            case "titulo":case "title":case "name":case "nombre":case "booktitle":case "album":return "Título";
            case "autor":case "autores":case "author":case "authors":case "artist":case "artista":return "Autor / artista";
            case "isbn":case "ean":case "upc":case "barcode":case "codigodebarras":case "identificador":return ISBN;
            case "isbn10":return "ISBN-10";
            case "isbn13":return "ISBN-13";
            case "issn":return "ISSN";
            case "editorial":case "publisher":case "label":case "sello":return "Editorial / sello";
            case "year":case "ano":case "publicationyear":return "Año";
            case "categoria":case "type":case "tipo":return "category";
            case "volume":case "volumen":case "tomo":case "numero":return "Número / tomo";
            case "pages":case "paginas":return "Páginas";
            case "price":case "cost":case "precio":return "Precio";
            case "currency":return "Moneda";
            case "notes":case "description":return "Notas";
            case "language":return "Idioma";
            case "genre":return "Género";
            case "edition":return "Edición";
            case "series":return "Serie";
            case "status":return "Estado";
            default:return header;
        }
    }
    static Parsed parse(Source src,List<String> mapping,String defaultCategory)throws Exception{
        if(mapping.size()!=src.headers.size())throw new IOException("Mapeo de columnas inválido");
        if(defaultCategory.trim().isEmpty())throw new IOException("Categoría predeterminada vacía");
        Set<String> mapped=new HashSet<>();
        for(String s:mapping)if(!s.isEmpty()&&!mapped.add(s))throw new IOException("Dos columnas apuntan a «"+s+"». Corrige la asociación.");
        if(!mapped.contains("Título")&&!mapped.contains("fields_json"))throw new IOException("Asocia una columna al campo Título");
        JSONObject result=Catalog.initial(),cats=result.getJSONObject("categories");JSONArray items=result.getJSONArray("items");
        Parsed parsed=new Parsed(result);Set<String> ids=new HashSet<>();
        for(int i=1;i<src.rows.size();i++){
            List<String> vals=src.rows.get(i);
            if(vals.stream().allMatch(s->s.trim().isEmpty())){parsed.blank++;continue;}
            try{
                if(vals.size()!=mapping.size())throw new IOException("número de columnas incorrecto");
                Map<String,String> map=new LinkedHashMap<>();for(int k=0;k<mapping.size();k++)if(!mapping.get(k).isEmpty())map.put(mapping.get(k),vals.get(k));
                String cat=map.getOrDefault("category",defaultCategory).trim();if(cat.isEmpty())cat=defaultCategory;
                JSONObject item=Catalog.item(cat),fields=item.getJSONObject("fields");
                if(!map.getOrDefault("id","").trim().isEmpty())item.put("id",map.get("id").trim());
                if(!map.getOrDefault("fields_json","").isEmpty())fields=new JSONObject(map.get("fields_json"));
                for(Map.Entry<String,String> e:map.entrySet()){
                    String target=e.getKey();if(Arrays.asList(SPECIAL).contains(target))continue;
                    if(!e.getValue().isEmpty()||fields.has(target)||Arrays.asList(Catalog.COMMON).contains(target))fields.put(target,e.getValue());
                }
                if(fields.optString("Título").trim().isEmpty())throw new IOException("falta título");
                Iterator<String> fkeys=fields.keys();while(fkeys.hasNext())if(!(fields.get(fkeys.next()) instanceof String))throw new IOException("atributo no textual");
                item.put("fields",fields);
                if(!map.getOrDefault("updatedAt","").isEmpty())item.put("updatedAt",Long.parseLong(map.get("updatedAt")));
                if(!map.getOrDefault("photos_json","").isEmpty())item.put("photos",new JSONArray(map.get("photos_json")));
                JSONArray pics=item.getJSONArray("photos");if(pics.length()>12)throw new IOException("más de 12 fotos");
                for(int k=0;k<pics.length();k++)if(!(pics.get(k) instanceof String))throw new IOException("foto no válida");
                LinkedHashSet<String> template=new LinkedHashSet<>();
                JSONArray previous=cats.optJSONArray(cat);if(previous!=null)for(int k=0;k<previous.length();k++)template.add(previous.getString(k));
                if(!map.getOrDefault("category_fields_json","").isEmpty()){
                    template.clear();JSONArray extra=new JSONArray(map.get("category_fields_json"));
                    for(int k=0;k<extra.length();k++){Object field=extra.get(k);if(!(field instanceof String)||((String)field).trim().isEmpty())throw new IOException("campo de categoría inválido");template.add((String)field);}
                }
                // A regular custom column is promoted to a category field.
                for(String target:mapping)if(!target.isEmpty()&&!Arrays.asList(SPECIAL).contains(target)&&!Arrays.asList(Catalog.COMMON).contains(target)&&fields.has(target))template.add(target);
                String id=item.getString("id");if(!ids.add(id))throw new IOException("UUID repetido en el CSV");
                if(!map.getOrDefault("category_rules_json","").isEmpty()){
                    JSONObject rules=new JSONObject(map.get("category_rules_json"));Iterator<String> keys=rules.keys();while(keys.hasNext())FieldRules.validateRule(rules.getJSONObject(keys.next()));
                    JSONObject all=result.optJSONObject("categoryRules");if(all==null){all=new JSONObject();result.put("categoryRules",all);}all.put(cat,rules);
                }
                cats.put(cat,new JSONArray(template));items.put(item);
            }catch(Exception e){parsed.error(i+1,e.getMessage()==null?"registro inválido":e.getMessage());}
        }
        Catalog.checked(result);return parsed;
    }
}
