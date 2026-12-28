package com.vanlinux.katalog;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class MetadataSearchTest {
    @Test public void openLibraryKeepsEditionSeparate()throws Exception{
        JSONObject edition=new JSONObject().put("key","/books/OL123M").put("title","Edición elegida").put("isbn",new JSONArray().put("9780306406157")).put("publisher",new JSONArray().put("Editorial A")).put("publish_year",new JSONArray().put(1990));
        JSONObject work=new JSONObject().put("key","/works/OL456W").put("title","Obra").put("author_name",new JSONArray().put("Autora")).put("isbn",new JSONArray().put("9791090636071")).put("editions",new JSONObject().put("docs",new JSONArray().put(edition)));
        MetadataSearch.Result r=MetadataSearch.openLibrary(new JSONObject().put("docs",new JSONArray().put(work))).get(0);
        assertEquals("Edición elegida",r.title());assertEquals("9780306406157",r.fields.get(MetadataSearch.CODE));assertEquals("1990",r.fields.get("Año"));assertTrue(r.cover.contains("OL123M"));
        work.remove("editions");r=MetadataSearch.openLibrary(new JSONObject().put("docs",new JSONArray().put(work))).get(0);assertFalse(r.fields.containsKey(MetadataSearch.CODE));
    }
    @Test public void googleParsesVolumeAndRejectsUnrelatedCoverHost()throws Exception{
        JSONObject v=new JSONObject().put("title","Libro").put("publishedDate","2020-06-04").put("imageLinks",new JSONObject().put("thumbnail","https://evil.example/cover.jpg"));
        MetadataSearch.Result r=MetadataSearch.google(new JSONObject().put("items",new JSONArray().put(new JSONObject().put("id","abc").put("volumeInfo",v)))).get(0);
        assertEquals("2020",r.fields.get("Año"));assertEquals("",r.cover);assertFalse(MetadataSearch.validCover("http://books.google.com/image"));assertTrue(MetadataSearch.validCover("https://books.google.com/books/content?id=abc"));
    }
    @Test public void musicUsesReleaseNotReleaseGroup()throws Exception{
        String id="12345678-1234-1234-1234-123456789abc";JSONObject v=new JSONObject().put("title","Álbum").put("id",id).put("country","MX").put("barcode","123456789012").put("media",new JSONArray().put(new JSONObject().put("format","12\" Vinyl").put("track-count",8))).put("artist-credit",new JSONArray().put(new JSONObject().put("name","Artista"))).put("label-info",new JSONArray().put(new JSONObject().put("catalog-number","ABC-12").put("label",new JSONObject().put("name","Sello"))));
        MetadataSearch.Result r=MetadataSearch.musicbrainz(new JSONObject().put("releases",new JSONArray().put(v))).get(0);
        assertEquals("Artista",r.fields.get("Autor / artista"));assertEquals("ABC-12",r.fields.get("Número de catálogo"));assertEquals("8",r.fields.get("Pistas"));assertTrue(r.cover.contains(id));
    }
}
