package com.vanlinux.katalog;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MigrationTest {
    @Test public void legacyCatalogMigratesPersistsAndExports()throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        JSONObject legacy=Catalog.initial();
        legacy.getJSONObject("categories").put("Especial",Catalog.array("Firma"));
        JSONObject old=Catalog.item("Especial");
        old.getJSONObject("fields").put("Título","Ejemplar").put("Firma","Autógrafo").put("ISBN-10","0306406152");
        Bitmap bitmap=Bitmap.createBitmap(8,10,Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes);bitmap.recycle();
        String encoded=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
        old.getJSONArray("photos").put(encoded);
        legacy.getJSONArray("items").put(old);
        File file=new File(ctx.getFilesDir(),"catalog-v1.json");
        try(FileOutputStream out=new FileOutputStream(file)){out.write(legacy.toString().getBytes(StandardCharsets.UTF_8));}
        Catalog first=new Catalog(ctx);
        assertTrue(first.migrated);assertTrue(file.exists());assertEquals(1,first.items().length());
        JSONObject record=first.list().get(0);
        assertEquals(old.getString("id"),record.getString("id"));assertEquals("Autógrafo",Catalog.field(record,"Firma"));
        assertTrue(Catalog.codes(record).contains("9780306406157"));
        String ref=record.getJSONArray("photos").getString(0);
        assertTrue(first.photos.exists(ref));assertEquals(encoded,first.photos.base64(ref));
        StringWriter json=new StringWriter();first.writeJson(json);
        JSONObject portable=Catalog.checked(new JSONObject(json.toString()));
        assertEquals(encoded,portable.getJSONArray("items").getJSONObject(0).getJSONArray("photos").getString(0));
        StringWriter csv=new StringWriter();first.writeCsv(csv);
        JSONObject csvRoundtrip=Catalog.fromCsv(csv.toString());
        assertEquals("Autógrafo",Catalog.field(csvRoundtrip.getJSONArray("items").getJSONObject(0),"Firma"));
        assertEquals(0,first.merge(portable));
        first.close();
        Catalog second=new Catalog(ctx);assertFalse(second.migrated);assertEquals(1,second.items().length());
        JSONObject draft=Catalog.copy(second.list().get(0));draft.getJSONObject("fields").put("Título","Modificado");second.save(draft);
        assertEquals("Modificado",Catalog.title(second.list().get(0)));
        second.delete(draft.getString("id"));assertEquals(0,second.items().length());
        second.cleanupPhotos();assertFalse(second.photos.exists(ref));assertTrue(file.exists());
        assertEquals(1,second.merge(portable));assertTrue(second.photos.exists(ref));
        second.close();
    }
}
