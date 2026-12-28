package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Search only after user confirms. No accounts, catalogue upload or background scraping. */
final class MetadataSearch {
    static final String OL="Open Library", GOOGLE="Google Books", MUSIC="MusicBrainz";
    static final String CODE="Identificador (ISBN / ISSN / EAN / UPC)";
    static final class Result {
        final String provider;final Map<String,String> fields=new LinkedHashMap<>();String cover="",source="";
        Result(String p){provider=p;}
        void put(String k,String v){if(v!=null&&!v.trim().isEmpty()&&!"null".equals(v))fields.put(k,v.trim());}
        String title(){return fields.getOrDefault("Título","Sin título");}
        String description(){return title()+"\n"+String.join(" · ",nonempty(fields.get("Autor / artista"),fields.get("Editorial / sello"),fields.get("Año"),fields.get("Formato"),fields.get("País"),fields.get(CODE)))+"\n"+provider;}
        private static List<String> nonempty(String... a){List<String> out=new ArrayList<>();for(String s:a)if(s!=null&&!s.isEmpty())out.add(s);return out;}
    }
    static String encode(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    static String phrase(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
    static List<Result> search(String provider,String title,String author,String code,String key)throws Exception{
        if(title.trim().isEmpty()&&code.trim().isEmpty())throw new IOException("Escribe un título o identificador");
        String url;
        if(OL.equals(provider)){
            String isbn=Isbn.canonical(code);if(!code.isEmpty()&&isbn==null)throw new IOException("El ISBN no es válido");
            String query=isbn!=null?"isbn:"+isbn:"title:"+phrase(title)+(author.isEmpty()?"":" AND author:"+phrase(author));
            url="https://openlibrary.org/search.json?q="+encode(query)+"&lang=es&limit=12&fields=key,title,author_name,first_publish_year,editions,editions.key,editions.title,editions.isbn,editions.publisher,editions.publish_year,editions.language,editions.cover_i,editions.number_of_pages_median";
        }else if(GOOGLE.equals(provider)){
            String isbn=Isbn.canonical(code);if(!code.isEmpty()&&isbn==null)throw new IOException("El ISBN no es válido");
            String query=isbn!=null?"isbn:"+isbn:"intitle:"+phrase(title)+(author.isEmpty()?"":" inauthor:"+phrase(author));
            if(key.trim().isEmpty())throw new IOException("Google Books requiere una clave API del proyecto");
            url="https://www.googleapis.com/books/v1/volumes?q="+encode(query)+"&maxResults=12&printType=books&key="+encode(key.trim());
        }else if(MUSIC.equals(provider)){
            String barcode=Catalog.normalizedCode(code);if(!barcode.isEmpty()&&!barcode.matches("[0-9]{6,14}"))throw new IOException("Escribe un código de barras numérico");
            String query=barcode.isEmpty()?"release:"+phrase(title)+(author.isEmpty()?"":" AND artist:"+phrase(author)):"barcode:"+barcode;
            url="https://musicbrainz.org/ws/2/release/?query="+encode(query)+"&fmt=json&limit=12";
            throttle();
        }else throw new IOException("Proveedor desconocido");
        byte[] bytes=request(url,2*1024*1024,false);
        JSONObject json=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        if(OL.equals(provider))return openLibrary(json);if(GOOGLE.equals(provider))return google(json);return musicbrainz(json);
    }
    private static long lastMusic;
    private static synchronized void throttle()throws InterruptedException{long now=android.os.SystemClock.elapsedRealtime(),wait=1100-(now-lastMusic);if(wait>0)Thread.sleep(wait);lastMusic=android.os.SystemClock.elapsedRealtime();}
    static List<Result> openLibrary(JSONObject root){
        List<Result> out=new ArrayList<>();JSONArray docs=root.optJSONArray("docs");
        for(int i=0;docs!=null&&i<docs.length()&&out.size()<12;i++){
            JSONObject w=docs.optJSONObject(i);if(w==null)continue;JSONObject e=null,editions=w.optJSONObject("editions");if(editions!=null){JSONArray a=editions.optJSONArray("docs");if(a!=null)e=a.optJSONObject(0);}
            Result r=new Result(OL);r.put("Título",w.optString("title"));r.put("Autor / artista",join(w.optJSONArray("author_name")));r.put("Año de primera publicación",w.optString("first_publish_year"));
            String work=w.optString("key");if(work.matches("/works/OL[0-9]+W"))r.source="https://openlibrary.org"+work;
            // Work-level ISBN/publisher lists are deliberately never combined into a fictitious edition.
            if(e!=null){r.put("Título",e.optString("title",r.title()));r.put("Editorial / sello",join(e.optJSONArray("publisher")));r.put("Año",first(e.optJSONArray("publish_year")));r.put("Idioma",join(e.optJSONArray("language")));r.put("Páginas",e.optString("number_of_pages_median"));isbn(r,e.optJSONArray("isbn"));String id=e.optString("key");if(id.matches("/books/OL[0-9]+M")){r.source="https://openlibrary.org"+id;r.cover="https://covers.openlibrary.org/b/olid/"+id.substring(7)+"-L.jpg?default=false";}}
            if(r.fields.containsKey("Título"))out.add(r);
        }return out;
    }
    static List<Result> google(JSONObject root){
        List<Result> out=new ArrayList<>();JSONArray items=root.optJSONArray("items");
        for(int i=0;items!=null&&i<items.length()&&out.size()<12;i++){JSONObject item=items.optJSONObject(i),v=item==null?null:item.optJSONObject("volumeInfo");if(v==null)continue;
            Result r=new Result(GOOGLE);r.put("Título",v.optString("title"));r.put("Autor / artista",join(v.optJSONArray("authors")));r.put("Editorial / sello",v.optString("publisher"));r.put("Año",year(v.optString("publishedDate")));r.put("Idioma",v.optString("language"));r.put("Páginas",v.optString("pageCount"));r.put("Género",join(v.optJSONArray("categories")));
            JSONArray ids=v.optJSONArray("industryIdentifiers"),codes=new JSONArray();for(int j=0;ids!=null&&j<ids.length();j++){JSONObject id=ids.optJSONObject(j);if(id!=null&&id.optString("type").startsWith("ISBN"))codes.put(id.optString("identifier"));}isbn(r,codes);
            String id=item.optString("id");if(id.matches("[A-Za-z0-9_-]+"))r.source="https://books.google.com/books?id="+id;
            JSONObject images=v.optJSONObject("imageLinks");if(images!=null){String image=images.optString("thumbnail",images.optString("smallThumbnail"));if(image.startsWith("http://"))image="https://"+image.substring(7);if(validCover(image))r.cover=image;}
            if(r.fields.containsKey("Título"))out.add(r);
        }return out;
    }
    static List<Result> musicbrainz(JSONObject root){
        List<Result> out=new ArrayList<>();JSONArray items=root.optJSONArray("releases");
        for(int i=0;items!=null&&i<items.length()&&out.size()<12;i++){JSONObject v=items.optJSONObject(i);if(v==null)continue;Result r=new Result(MUSIC);
            r.put("Título",v.optString("title"));JSONArray credit=v.optJSONArray("artist-credit");StringBuilder artists=new StringBuilder();for(int j=0;credit!=null&&j<credit.length();j++){JSONObject a=credit.optJSONObject(j);if(a!=null){JSONObject artist=a.optJSONObject("artist");artists.append(a.optString("name",artist==null?"":artist.optString("name"))).append(a.optString("joinphrase"));}}
            r.put("Autor / artista",artists.toString());r.put("Año",year(v.optString("date")));r.put("País",v.optString("country"));r.put(CODE,v.optString("barcode"));r.put("Edición",v.optString("disambiguation"));
            JSONArray labels=v.optJSONArray("label-info");List<String> names=new ArrayList<>(),numbers=new ArrayList<>();for(int j=0;labels!=null&&j<labels.length();j++){JSONObject info=labels.optJSONObject(j);if(info==null)continue;JSONObject label=info.optJSONObject("label");if(label!=null&&!label.optString("name").isEmpty())names.add(label.optString("name"));String n=info.optString("catalog-number");if(!n.isEmpty())numbers.add(n);}
            r.put("Editorial / sello",String.join(", ",names));r.put("Número de catálogo",String.join(", ",numbers));
            JSONArray media=v.optJSONArray("media");List<String> formats=new ArrayList<>();int tracks=0;for(int j=0;media!=null&&j<media.length();j++){JSONObject m=media.optJSONObject(j);if(m==null)continue;String f=m.optString("format");if(!f.isEmpty())formats.add(f);tracks+=m.optInt("track-count");}r.put("Formato",String.join(" + ",formats));if(tracks>0)r.put("Pistas",String.valueOf(tracks));
            String id=v.optString("id");if(id.matches("[0-9a-fA-F-]{36}")){r.source="https://musicbrainz.org/release/"+id;r.cover="https://coverartarchive.org/release/"+id+"/front-500";}
            if(r.fields.containsKey("Título"))out.add(r);
        }return out;
    }
    private static void isbn(Result r,JSONArray ids){for(int i=0;ids!=null&&i<ids.length();i++){String s=Catalog.normalizedCode(ids.optString(i)),canonical=Isbn.canonical(s);if(canonical==null)continue;if(s.length()==10)r.put("ISBN-10",s);r.put("ISBN-13",canonical);r.put(CODE,canonical);break;}}
    private static String year(String s){return s.matches("[0-9]{4}.*")?s.substring(0,4):"";}
    private static String first(JSONArray a){return a==null?"":a.optString(0);}
    private static String join(JSONArray a){List<String> vals=new ArrayList<>();for(int i=0;a!=null&&i<a.length();i++){String s=a.optString(i);if(!s.isEmpty())vals.add(s);}return String.join(", ",vals);}
    static boolean validCover(String value){try{return allowed(new URL(value),true);}catch(Exception e){return false;}}
    private static boolean domain(String host,String d){return host.equals(d)||host.endsWith("."+d);}
    private static boolean allowed(URL url,boolean image){
        String h=url.getHost().toLowerCase(Locale.ROOT);if(!"https".equals(url.getProtocol())||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443))return false;
        if(image)return domain(h,"openlibrary.org")||domain(h,"archive.org")||domain(h,"coverartarchive.org")||domain(h,"google.com")||domain(h,"googleusercontent.com")||domain(h,"gstatic.com");
        return h.equals("openlibrary.org")||h.equals("www.googleapis.com")||h.equals("musicbrainz.org");
    }
    static byte[] cover(Result r)throws Exception{if(r.cover.isEmpty())throw new IOException("No se ofrece carátula");return request(r.cover,PhotoStore.MAX_IMAGE,true);}
    private static byte[] request(String address,int max,boolean image)throws Exception{
        URL url=new URL(address);
        for(int redirects=0;redirects<=3;redirects++){
            if(!allowed(url,image))throw new IOException("Dirección HTTPS no autorizada");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            try{c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","Katalog-Android/0.5.0 (https://github.com/VanLinux/katalog)");c.setRequestProperty("Accept",image?"image/*":"application/json");
                int status=c.getResponseCode();
                if(status>=300&&status<400&&image){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Redirección inválida");url=new URL(url,loc);continue;}
                if(status==429||status==503)throw new IOException("Servicio ocupado; espera un momento antes de reintentar");
                if(status==401||status==403)throw new IOException("Acceso rechazado; revisa la clave o los permisos del servicio");
                if(status==404&&image)throw new IOException("No hay carátula disponible para esta edición");
                if(status!=200)throw new IOException("El proveedor respondió HTTP "+status);
                try(InputStream in=c.getInputStream()){return PhotoStore.bytes(in,max);}
            }finally{c.disconnect();}
        }throw new IOException("Demasiadas redirecciones");
    }
}
