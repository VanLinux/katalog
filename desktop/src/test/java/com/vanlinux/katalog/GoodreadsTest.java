package com.vanlinux.katalog;

import org.json.*;
import org.junit.Test;
import java.util.*;
import java.nio.file.*;
import static org.junit.Assert.*;

public class GoodreadsTest {
    private JSONObject book(String cat,String title,String code)throws Exception{
        JSONObject o=DesktopStore.item(cat);o.getJSONObject("fields").put("Título",title).put("Autor / artista","Autor").put("ISBN-13",code);return o;
    }
    private Goodreads.Library library(String... rows)throws Exception{
        return Goodreads.parse("Book Id,Title,Author,ISBN,ISBN13,My Rating,Exclusive Shelf,Date Read,Owned Copies,Binding\r\n"+String.join("\r\n",rows));
    }
    @Test public void importAndComparePreservesCopiesAndReading()throws Exception{
        Goodreads.Library lib=library("123,Obra,Autor,=\"0306406152\",9780306406157,4,read,2025/10/12,1,Paperback".replace("=\"0306406152\"","\"=\"\"0306406152\"\"\""),"124,Otro,Autor,,9780140328721,0,to-read,,0,ebook");
        assertEquals(2,lib.books.size());assertEquals("9780306406157",Goodreads.isbn(lib.books.get(0)));
        assertEquals(CollectionTypes.DIGITAL,lib.books.get(1).getString("category"));
        JSONObject local=book("Libros","Obra","9780306406157");local.getJSONObject("fields").put("Calificación","5").put("Notas","Conservar");
        Goodreads.Comparison c=Goodreads.compare(Collections.singletonList(local),lib);assertEquals(1,c.matches.size());assertEquals(1,c.additions.size());
        List<JSONObject> fill=Goodreads.changes(c,false);JSONObject updated=fill.get(1);
        assertEquals(local.getString("id"),updated.getString("id"));assertEquals("5",Goodreads.f(updated,"Calificación"));assertEquals("Conservar",Goodreads.f(updated,"Notas"));
        assertEquals("4",Goodreads.f(Goodreads.changes(c,true).get(1),"Calificación"));
        assertEquals("2025-10-12",Goodreads.f(updated,CollectionTypes.END));
        assertEquals("Deseado",Goodreads.f(fill.get(0),"Estado"));
    }
    @Test public void deduplicatesExportAndAvoidsAmbiguousMatches()throws Exception{
        JSONObject a=book("Libros","Obra","9780306406157"),b=book(CollectionTypes.DIGITAL,"Obra","9780306406157"),c=book("Libros","Otro",""),d=book("CD","Álbum","9780140328721");
        Goodreads.Export out=Goodreads.export(Arrays.asList(a,b,c,d));assertEquals(1,out.count);assertEquals(1,out.duplicates);assertEquals(1,out.excluded);
        assertEquals(1,Goodreads.parse(out.csv).books.size());
        Goodreads.Comparison comparison=Goodreads.compare(Arrays.asList(a,b),Goodreads.parse(out.csv));assertEquals(1,comparison.ambiguous.size());assertEquals(0,comparison.additions.size());
        assertTrue(comparison.localOnly.isEmpty());
        b.getJSONObject("fields").put(CollectionTypes.LINK,a.getString("id"));assertEquals(1,CollectionTypes.related(a,Arrays.asList(a,b)).size());
    }
    @Test public void typeTemplateAndRuleRoundTrip()throws Exception{
        Path path=Files.createTempDirectory("katalog-types");
        try(DesktopStore store=new DesktopStore(path)){
            store.category("Novelas electrónicas",CollectionTypes.DIGITAL);
            assertEquals(CollectionTypes.digital().toString(),store.data.getJSONObject("categories").getJSONArray("Novelas electrónicas").toString());
            JSONArray fields=new JSONArray(Arrays.asList("Formato"));JSONObject rule=new JSONObject().put("type","Lista").put("options",new JSONArray(Arrays.asList("EPUB","PDF"))).put("required",true).put("default","EPUB");
            store.configureCategory("Novelas electrónicas",fields,new JSONObject().put("Formato",rule));JSONObject item=store.newItem("Novelas electrónicas");assertEquals("EPUB",CollectionTypes.field(item,"Formato"));
            item.getJSONObject("fields").put("Título","Prueba");store.save(item);
            item.getJSONObject("fields").put("Formato","inválido");try{store.save(item);fail("El campo no se validó");}catch(java.io.IOException expected){}
        }
        try(DesktopStore reopened=new DesktopStore(path)){assertEquals(1,reopened.list().size());assertEquals("EPUB",CollectionTypes.field(reopened.list().get(0),"Formato"));}
        try(java.util.stream.Stream<Path> files=Files.walk(path)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
    }
}
