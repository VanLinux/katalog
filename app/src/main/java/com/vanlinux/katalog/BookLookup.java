package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit, user-initiated lookups with a bounded HTTPS response. */
final class BookLookup {
    static final class Result {
        final Map<String,String> fields=new LinkedHashMap<>();
        String isbn;
        boolean hasCover;
    }
    static Result lookup(String code)throws Exception{
        String isbn=Isbn.canonical(code);if(isbn==null)throw new IOException("ISBN inválido");
        String key="ISBN:"+isbn;
        byte[] response=get("https://openlibrary.org/api/books?bibkeys="+key+"&format=json&jscmd=data",1024*1024);
        JSONObject book=new JSONObject(new String(response,StandardCharsets.UTF_8)).optJSONObject(key);
        if(book==null)return null;
        Result result=new Result();result.isbn=isbn;
        put(result,"Título",book.optString("title"));
        put(result,"Autor / artista",names(book.optJSONArray("authors")));
        put(result,"Editorial / sello",names(book.optJSONArray("publishers")));
        put(result,"Páginas",book.optString("number_of_pages"));
        String date=book.optString("publish_date");java.util.regex.Matcher year=java.util.regex.Pattern.compile("\\b(1[0-9]{3}|20[0-9]{2})\\b").matcher(date);if(year.find())put(result,"Año",year.group());
        put(result,"Identificador (ISBN / ISSN / EAN / UPC)",isbn);
        put(result,"ISBN-13",isbn);
        put(result,"ISBN-10",first(book.optJSONObject("identifiers"),"isbn_10"));
        result.hasCover=book.optJSONObject("cover")!=null;
        return result;
    }
    private static String first(JSONObject o,String k){JSONArray a=o==null?null:o.optJSONArray(k);return a==null?"":a.optString(0);}
    private static String names(JSONArray a){
        List<String> names=new ArrayList<>();for(int i=0;a!=null&&i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&!o.optString("name").isEmpty())names.add(o.optString("name"));}
        return String.join(", ",names);
    }
    private static void put(Result r,String key,String value){if(value!=null&&!value.trim().isEmpty()&&!"null".equals(value))r.fields.put(key,value);}
    static byte[] cover(String isbn)throws Exception{
        if(Isbn.canonical(isbn)==null)throw new IOException("ISBN inválido");
        return get("https://covers.openlibrary.org/b/isbn/"+isbn+"-L.jpg?default=false",PhotoStore.MAX_IMAGE);
    }
    private static byte[] get(String url,int max)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{
            c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","Katalog-Android/0.6.0 (https://github.com/VanLinux/katalog)");
            int code=c.getResponseCode();
            // Cover service can redirect to its CDN. Follow at most two HTTPS redirects
            // to the expected Open Library/Internet Archive domains.
            if(code>=300&&code<400){
                String location=c.getHeaderField("Location");
                if(location==null)throw new IOException("Respuesta sin dirección");
                URL next=new URL(new URL(url),location);String host=next.getHost().toLowerCase(Locale.ROOT);
                if(!"https".equals(next.getProtocol())||!(host.equals("openlibrary.org")||host.endsWith(".openlibrary.org")||host.equals("archive.org")||host.endsWith(".archive.org")))throw new IOException("Redirección no compatible");
                HttpURLConnection redirected=(HttpURLConnection)next.openConnection();redirected.setConnectTimeout(10000);redirected.setReadTimeout(15000);redirected.setInstanceFollowRedirects(false);redirected.setRequestProperty("User-Agent","Katalog-Android/0.6.0");
                try{if(redirected.getResponseCode()!=200)throw new IOException("El servicio no devolvió el archivo");try(InputStream in=redirected.getInputStream()){return PhotoStore.bytes(in,max);}}finally{redirected.disconnect();}
            }
            if(code!=200)throw new IOException("Open Library respondió HTTP "+code);
            try(InputStream in=c.getInputStream()){return PhotoStore.bytes(in,max);}
        }finally{c.disconnect();}
    }
}
