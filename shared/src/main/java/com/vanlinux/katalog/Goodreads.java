package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/** Explicit offline Goodreads CSV exchange. No credentials, API keys or private APIs. */
final class Goodreads {
    static final String URL="https://www.goodreads.com/review/import";
    static final String ID="Goodreads ID", LINK="Goodreads URL", SHELVES="Estanterías Goodreads";
    static final String CODE=MetadataSearch.CODE;
    static final List<String> HEADER=Arrays.asList("Book Id","Title","Author","ISBN","ISBN13","My Rating","Publisher","Number of Pages","Year Published","Date Read","Date Added","Bookshelves","Exclusive Shelf","My Review","Owned Copies");
    static String f(JSONObject o,String k){return CollectionTypes.field(o,k);}
    static boolean book(JSONObject o){return CollectionTypes.readable(o)&&!"Revistas".equals(o.optString("category"));}
    static String unwrap(String raw){String s=raw.trim();if(s.startsWith("=\"")&&s.endsWith("\"")&&s.length()>=3)s=s.substring(2,s.length()-1);if(s.startsWith("'"))s=s.substring(1);return s.trim();}
    static String isbn(JSONObject o){for(String k:Arrays.asList("ISBN-13","ISBN-10",CODE)){String c=Isbn.canonical(unwrap(f(o,k)));if(c!=null)return c;}return "";}
    static String id(JSONObject o){String s=f(o,ID).trim();return s.matches("[0-9]{1,20}")?s:"";}
    static String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static String titleKey(JSONObject o){String a=norm(f(o,"Autor / artista")),t=norm(f(o,"Título"));return a.isEmpty()||t.isEmpty()?"":t+"\u001f"+a;}
    static boolean idMatch(JSONObject a,JSONObject b){return !id(a).isEmpty()&&id(a).equals(id(b));}
    static boolean conflictingId(JSONObject a,JSONObject b){return !id(a).isEmpty()&&!id(b).isEmpty()&&!id(a).equals(id(b));}
    static boolean exact(JSONObject a,JSONObject b){String x=isbn(a),y=isbn(b);return !conflictingId(a,b)&&(x.isEmpty()||y.isEmpty()||x.equals(y))&&(idMatch(a,b)||(!x.isEmpty()&&x.equals(y)));}
    static String date(String v){if(v==null||v.trim().isEmpty())return "";try{return LocalDate.parse(v.trim().replace('/','-')).toString();}catch(Exception ignored){return "";}}
    static String goodDate(String v){return date(v).replace('-','/');}
    static String rating(String s){return s.matches("[1-5]")?s:"";}
    static String shelf(JSONObject o){String s=f(o,"Estado de lectura");if(Arrays.asList("Terminado","Leído").contains(s))return "read";if("En progreso".equals(s)||"Leyendo".equals(s))return "currently-reading";return "to-read";}
    static String safe(String text){String s=text.trim();return !s.isEmpty()&&"=+-@".indexOf(s.charAt(0))>=0?"'"+text:text;}
    private static void put(JSONObject fields,String k,String v)throws JSONException{if(v!=null&&!v.trim().isEmpty())fields.put(k,v.trim());}
    static final class Library {final List<JSONObject> books=new ArrayList<>();int invalid,duplicates;}
    static Library parse(String raw)throws Exception{
        List<List<String>> rows=Csv.parse(raw);if(rows.isEmpty())throw new IOException("CSV vacío");
        Map<String,Integer> header=new HashMap<>();for(int i=0;i<rows.get(0).size();i++)header.put(rows.get(0).get(i).trim().toLowerCase(Locale.ROOT),i);
        if(!header.containsKey("title")||!header.containsKey("author")||(!header.containsKey("book id")&&!header.containsKey("isbn")&&!header.containsKey("isbn13")))throw new IOException("No parece un CSV de Goodreads: se necesitan Title, Author y Book Id o ISBN.");
        Library lib=new Library();Set<String> ids=new HashSet<>(),isbns=new HashSet<>();
        for(int n=1;n<rows.size();n++){
            List<String> row=rows.get(n);if(row.stream().allMatch(v->v.trim().isEmpty()))continue;
            java.util.function.Function<String,String> get=k->{Integer i=header.get(k.toLowerCase(Locale.ROOT));return i==null||i>=row.size()?"":row.get(i).trim();};
            String title=get.apply("Title"),author=get.apply("Author"),bid=get.apply("Book Id");if(title.isEmpty()||row.size()!=rows.get(0).size()){lib.invalid++;continue;}
            if(!bid.matches("[0-9]{1,20}"))bid="";
            String i13=Isbn.canonical(unwrap(get.apply("ISBN13"))),i10=Isbn.canonical(unwrap(get.apply("ISBN")));String code=i13!=null?i13:i10!=null?i10:"";
            if(i13!=null&&i10!=null&&!i13.equals(i10)){lib.invalid++;continue;}
            if((!bid.isEmpty()&&ids.contains(bid))||(!code.isEmpty()&&isbns.contains(code))){lib.duplicates++;continue;}
            if(!bid.isEmpty())ids.add(bid);if(!code.isEmpty())isbns.add(code);
            String shelf=get.apply("Exclusive Shelf").toLowerCase(Locale.ROOT),owned=get.apply("Owned Copies");
            JSONObject f=new JSONObject();put(f,"Título",title);put(f,"Autor / artista",author);put(f,ID,bid);if(!bid.isEmpty())put(f,LINK,"https://www.goodreads.com/book/show/"+bid);
            put(f,CODE,code);put(f,"ISBN-13",code);String ten=unwrap(get.apply("ISBN"));if(ten.matches("[0-9]{9}[0-9Xx]")&&i10!=null)put(f,"ISBN-10",ten.toUpperCase(Locale.ROOT));
            put(f,"Editorial / sello",get.apply("Publisher"));put(f,"Páginas",get.apply("Number of Pages"));put(f,"Año",get.apply("Year Published"));put(f,"Encuadernación",get.apply("Binding"));
            put(f,"Estado de lectura",shelf.equals("read")?"Terminado":shelf.equals("currently-reading")?"En progreso":shelf.equals("to-read")?"Pendiente":"");
            if("read".equals(shelf))put(f,CollectionTypes.PROGRESS,"100");
            put(f,CollectionTypes.END,date(get.apply("Date Read")));put(f,"Fecha de alta en Goodreads",date(get.apply("Date Added")));put(f,"Calificación",rating(get.apply("My Rating")));put(f,SHELVES,get.apply("Bookshelves"));put(f,CollectionTypes.REVIEW,get.apply("My Review"));
            int copies=0;try{copies=Math.max(0,Integer.parseInt(owned));}catch(Exception ignored){}
            String state=copies>0?"En colección":shelf.equals("to-read")?"Deseado":"Sin confirmar";
            f.put("Estado",state);if(copies>0)f.put("Ejemplares",Integer.toString(copies));
            String binding=get.apply("Binding").toLowerCase(Locale.ROOT);String category=binding.contains("ebook")||binding.contains("kindle")||binding.contains("digital")?CollectionTypes.DIGITAL:"Libros";
            if(category.equals(CollectionTypes.DIGITAL))put(f,"Formato",get.apply("Binding"));
            lib.books.add(new JSONObject().put("id",UUID.randomUUID().toString()).put("category",category).put("fields",f).put("updatedAt",System.currentTimeMillis()).put("photos",new JSONArray()));
        }return lib;
    }
    static final class Match {final JSONObject incoming,local;Match(JSONObject i,JSONObject l){incoming=i;local=l;}}
    static final class Comparison {
        final Library library;final List<JSONObject> additions=new ArrayList<>(),ambiguous=new ArrayList<>(),localOnly=new ArrayList<>();final List<Match> matches=new ArrayList<>();
        Comparison(Library library){this.library=library;}
        String summary(){return matches.size()+" coincidencias exactas · "+additions.size()+" solo en Goodreads · "+localOnly.size()+" solo en Katalog · "+ambiguous.size()+" por revisar\n"+library.invalid+" filas inválidas · "+library.duplicates+" duplicadas en el CSV";}
    }
    static Comparison compare(List<JSONObject> local,Library external){
        Comparison result=new Comparison(external);Set<String> present=new HashSet<>(),used=new HashSet<>();
        // Index once: catalogues can contain thousands of records.
        Map<String,List<JSONObject>> index=new HashMap<>();
        for(JSONObject o:local)if(book(o))for(String key:keys(o))index.computeIfAbsent(key,k->new ArrayList<>()).add(o);
        for(JSONObject remote:external.books){
            Set<JSONObject> candidates=new LinkedHashSet<>();for(String key:keys(remote))candidates.addAll(index.getOrDefault(key,Collections.emptyList()));
            List<JSONObject> exact=new ArrayList<>(),possible=new ArrayList<>();
            for(JSONObject o:candidates){if(exact(o,remote))exact.add(o);else if((!titleKey(o).isEmpty()&&titleKey(o).equals(titleKey(remote)))||idMatch(o,remote)||(!isbn(o).isEmpty()&&isbn(o).equals(isbn(remote))))possible.add(o);}
            // Do not overwrite either edition when the ISBN and Goodreads ID point to different books.
            if(exact.size()==1&&possible.stream().noneMatch(o->idMatch(o,remote)||(!isbn(o).isEmpty()&&isbn(o).equals(isbn(remote))))&&!used.contains(exact.get(0).optString("id"))){JSONObject o=exact.get(0);result.matches.add(new Match(remote,o));present.add(o.optString("id"));used.add(o.optString("id"));}
            else if(!exact.isEmpty()||!possible.isEmpty()){result.ambiguous.add(remote);for(JSONObject o:candidates)present.add(o.optString("id"));}
            else result.additions.add(remote);
        }
        Set<String> presentGroups=new HashSet<>();for(JSONObject o:local)if(present.contains(o.optString("id")))presentGroups.add(CollectionTypes.group(o));for(JSONObject o:local)if(book(o)&&!present.contains(o.optString("id"))&&!presentGroups.contains(CollectionTypes.group(o)))result.localOnly.add(o);
        return result;
    }
    private static List<String> keys(JSONObject o){List<String> k=new ArrayList<>();if(!id(o).isEmpty())k.add("id:"+id(o));if(!isbn(o).isEmpty())k.add("isbn:"+isbn(o));if(!titleKey(o).isEmpty())k.add("title:"+titleKey(o));return k;}
    static List<JSONObject> changes(Comparison c,boolean updateReading)throws Exception{
        List<JSONObject> out=new ArrayList<>(c.additions);
        for(Match m:c.matches){JSONObject copy=SyncEngine.copy(m.local),dest=copy.getJSONObject("fields"),src=m.incoming.getJSONObject("fields");Iterator<String> keys=src.keys();while(keys.hasNext()){String k=keys.next(),v=src.optString(k);if(v.isEmpty()||Arrays.asList("Estado","Ejemplares").contains(k))continue;
                if(!updateReading&&Arrays.asList(CollectionTypes.PROGRESS,CollectionTypes.END).contains(k)&&!dest.optString("Estado de lectura").isEmpty()&&!dest.optString("Estado de lectura").equals(src.optString("Estado de lectura")))continue;
                boolean reading=Arrays.asList("Estado de lectura","Calificación",CollectionTypes.PROGRESS,CollectionTypes.END,CollectionTypes.REVIEW,SHELVES).contains(k);
                if(dest.optString(k).trim().isEmpty()||(updateReading&&reading))dest.put(k,v);
            }
            if(updateReading&&!src.optString("Estado de lectura").isEmpty()&&!src.optString("Estado de lectura").equals("Terminado")&&"Terminado".equals(f(m.local,"Estado de lectura")))dest.put(CollectionTypes.PROGRESS,"").put(CollectionTypes.END,"");
            if(!dest.toString().equals(m.local.getJSONObject("fields").toString())){copy.put("updatedAt",System.currentTimeMillis());out.add(copy);}
        }return out;
    }
    static final class Export {final String csv;final int count,excluded,duplicates;Export(String c,int n,int e,int d){csv=c;count=n;excluded=e;duplicates=d;}}
    static Export export(List<JSONObject> items){
        List<List<String>> rows=new ArrayList<>();rows.add(HEADER);Set<String> codes=new HashSet<>(),groups=new HashSet<>();int excluded=0,duplicates=0;
        for(JSONObject o:items){if(!book(o))continue;String isbn=isbn(o);if(isbn.isEmpty()){excluded++;continue;}
            String group=CollectionTypes.group(o);if(codes.contains(isbn)||groups.contains(group)){duplicates++;continue;}codes.add(isbn);groups.add(group);
            String copies="";if(Arrays.asList("En colección","Prestado").contains(f(o,"Estado"))){copies=f(o,"Ejemplares");if(!copies.matches("[1-9][0-9]{0,5}"))copies="1";}
            List<String> row=Arrays.asList(id(o),f(o,"Título"),f(o,"Autor / artista"),isbn,isbn,rating(f(o,"Calificación")),f(o,"Editorial / sello"),f(o,"Páginas"),f(o,"Año"),goodDate(f(o,CollectionTypes.END)),goodDate(f(o,"Fecha de adquisición")),f(o,SHELVES),shelf(o),f(o,CollectionTypes.REVIEW),copies);
            List<String> clean=new ArrayList<>();for(String s:row)clean.add(safe(s));rows.add(clean);
        }return new Export(Csv.write(rows),rows.size()-1,excluded,duplicates);
    }
}
