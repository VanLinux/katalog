package com.vanlinux.katalog;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class SyncAndroidTest {
    @Test public void localEditsAndTombstonesSurviveDatabaseReload()throws Exception{
        Catalog c=new Catalog(RuntimeEnvironment.getApplication());JSONObject remote;
        JSONObject item=Catalog.item("Libros");item.getJSONObject("fields").put("Título","Original");c.save(item);
        remote=SyncEngine.plan(SyncEngine.reconcile(Catalog.initial(),"desktop"),c.data).resolve(Collections.emptyMap(),"desktop");
        JSONObject b=remote.getJSONArray("items").getJSONObject(0);b.getJSONObject("fields").put("Título","Editado en escritorio");SyncEngine.reconcile(remote,"desktop");
        SyncEngine.Plan plan=SyncEngine.plan(c.data,remote);assertEquals(1,plan.updates);JSONObject merged=plan.resolve(Collections.emptyMap(),c.device);c.applySync(merged,plan.base);assertEquals("Editado en escritorio",Catalog.title(c.list().get(0)));
        c.delete(item.getString("id"));c.close();Catalog again=new Catalog(RuntimeEnvironment.getApplication());
        assertEquals(0,again.items().length());SyncEngine.Plan deletion=SyncEngine.plan(remote,again.data);assertEquals(1,deletion.deletions);assertEquals(0,deletion.resolve(Collections.emptyMap(),"desktop").getJSONArray("items").length());again.close();
    }
}
