package com.vanlinux.katalog;
import org.json.*;
import org.junit.Test;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;
public class SyncEngineTest {
    static JSONObject one(String title)throws Exception{JSONObject data=DesktopStore.initial(),item=DesktopStore.item("Libros");item.getJSONObject("fields").put("Título",title);data.getJSONArray("items").put(item);return data;}
    static JSONObject item(JSONObject data)throws Exception{return data.getJSONArray("items").getJSONObject(0);}
    @Test public void restoresAddsAndDetectsConcurrentEdits()throws Exception{
        JSONObject a=SyncEngine.reconcile(one("Original"),"phone"),b=SyncEngine.plan(SyncEngine.reconcile(DesktopStore.initial(),"pc"),a).resolve(Map.of(),"pc");
        assertEquals("Original",DesktopStore.field(item(b),"Título"));item(a).getJSONObject("fields").put("Título","Teléfono");SyncEngine.reconcile(a,"phone");
        item(b).getJSONObject("fields").put("Título","Computadora");SyncEngine.reconcile(b,"pc");
        SyncEngine.Plan p=SyncEngine.plan(a,b);assertEquals(1,p.conflicts.size());String id=p.conflicts.get(0).id;JSONObject merged=p.resolve(Map.of(id,SyncEngine.Choice.BOTH),"phone");assertEquals(2,merged.getJSONArray("items").length());assertEquals(0,SyncEngine.plan(merged,b).conflicts.size());
    }
    @Test public void propagatesDeletesButNotMissingRecords()throws Exception{
        JSONObject a=SyncEngine.reconcile(one("A"),"phone"),b=SyncEngine.plan(DesktopStore.initial(),a).resolve(Map.of(),"pc");
        assertEquals(0,SyncEngine.plan(a,DesktopStore.initial()).deletions);a.getJSONArray("items").remove(0);SyncEngine.reconcile(a,"phone");
        SyncEngine.Plan p=SyncEngine.plan(b,a);assertEquals(1,p.deletions);JSONObject merged=p.resolve(Map.of(),"pc");assertEquals(0,merged.getJSONArray("items").length());assertEquals(0,SyncEngine.plan(merged,b).additions);
        item(b).getJSONObject("fields").put("Título","Editado");SyncEngine.reconcile(b,"pc");assertEquals(1,SyncEngine.plan(a,b).conflicts.size());
    }
    @Test public void respectsDominanceAndLegacyConflict()throws Exception{
        JSONObject a=SyncEngine.reconcile(one("A"),"phone"),b=SyncEngine.plan(DesktopStore.initial(),a).resolve(Map.of(),"pc");item(a).getJSONObject("fields").put("Título","B");SyncEngine.reconcile(a,"phone");
        SyncEngine.Plan p=SyncEngine.plan(b,a);assertEquals(1,p.updates);assertEquals(0,p.conflicts.size());assertEquals("B",DesktopStore.field(item(p.resolve(Map.of(),"pc")),"Título"));
        JSONObject legacy=SyncEngine.copy(a);legacy.remove("sync");item(legacy).getJSONObject("fields").put("Título","Legacy");assertEquals(1,SyncEngine.plan(a,legacy).conflicts.size());
    }
    @Test public void archiveRoundTripAndStore()throws Exception{
        Path temp=Files.createTempDirectory("katalog-test"),archive=temp.resolve("portable.katalog");byte[] image={1,2,3,4};
        try(DesktopStore a=new DesktopStore(temp.resolve("a"))){JSONObject item=DesktopStore.item("Libros");item.getJSONObject("fields").put("Título","Ejemplo");String id=a.addPhoto(image);item.getJSONArray("photos").put(id);a.save(item);a.exportFile(archive);}
        try(DesktopStore b=new DesktopStore(temp.resolve("b"))){PortableArchive.Manifest m;try(InputStream in=Files.newInputStream(archive)){m=PortableArchive.inspect(in);}SyncEngine.Plan p=SyncEngine.plan(b.data,m.catalog);b.importFile(archive,m,p,Map.of());JSONObject o=item(b.data);assertArrayEquals(image,b.raw(o.getJSONArray("photos").getString(0)));assertEquals("Ejemplo",DesktopStore.field(o,"Título"));}
        try(DesktopStore b=new DesktopStore(temp.resolve("b"))){assertEquals(1,b.list().size());}
    }
}
