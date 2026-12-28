package com.vanlinux.katalog;

import android.content.Context;
import android.graphics.Bitmap;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImportBackupTest {
    private static JSONObject book(String title,String isbn)throws Exception{
        JSONObject o=Catalog.item("Libros");o.getJSONObject("fields").put("Título",title).put("ISBN-13",isbn).put("Autor / artista","Autora");
        return o;
    }
    @Test public void mappedCsvValidatesAndPreservesCustomFields()throws Exception{
        CsvImport.Source source=new CsvImport.Source("Libro;Escritor;ISBN;Puntuación;Ignorar\nUno;Ana;9780306406157;9;X\n;Eva;;7;Y\nTres;Eva;;6;Z\n");
        List<String> mapping=Arrays.asList("Título","Autor / artista","ISBN-13","Puntuación","");
        CsvImport.Parsed parsed=CsvImport.parse(source,mapping,"Libros");
        assertEquals(1,parsed.invalid);assertEquals(2,parsed.catalog.getJSONArray("items").length());assertTrue(parsed.errors.get(0).contains("Fila 3"));
        JSONObject first=parsed.catalog.getJSONArray("items").getJSONObject(0);
        assertEquals("Ana",Catalog.field(first,"Autor / artista"));assertEquals("9",Catalog.field(first,"Puntuación"));assertFalse(first.getJSONObject("fields").has("Ignorar"));
        assertTrue(parsed.catalog.getJSONObject("categories").getJSONArray("Libros").toString().contains("Puntuación"));
        CsvImport.Source aliases=new CsvImport.Source("Title,Author,ISBN,Publisher,Year\nA,B,C,D,E\n");
        assertEquals(Arrays.asList("Título","Autor / artista",CsvImport.ISBN,"Editorial / sello","Año"),aliases.defaults());
        try{CsvImport.parse(source,Arrays.asList("Título","Título","ISBN-13","Puntuación",""),"Libros");fail("duplicate mapping");}catch(IOException expected){}
    }
    @Test public void duplicatePoliciesAreIdempotentAndRespectCopies()throws Exception{
        JSONObject stored=book("Original","9780306406157"),same=Catalog.copy(stored);
        same.getJSONObject("fields").put("Título","Actualizado");
        JSONObject copy=book("Otro ejemplar","0306406152"),fresh=book("Nuevo","9791090636071");
        JSONObject incoming=Catalog.initial();incoming.getJSONArray("items").put(same).put(copy).put(fresh);
        List<JSONObject> current=Collections.singletonList(stored);
        ImportPlanner.Plan skip=ImportPlanner.build(incoming,current,ImportPlanner.Mode.SKIP_POSSIBLE);
        assertEquals(1,skip.added);assertEquals(2,skip.skipped);assertEquals(1,skip.possible);
        ImportPlanner.Plan preserve=ImportPlanner.build(incoming,current,ImportPlanner.Mode.PRESERVE_COPIES);
        assertEquals(2,preserve.added);assertEquals(1,preserve.skipped);
        ImportPlanner.Plan update=ImportPlanner.build(incoming,current,ImportPlanner.Mode.UPDATE_UUID);
        assertEquals(2,update.added);assertEquals(1,update.updated);
    }
    @Test public void archiveRoundTripAndCorruptionRollback()throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        Catalog c=new Catalog(ctx);
        c.category("Especial","Firma");
        JSONObject a=Catalog.item("Especial");a.getJSONObject("fields").put("Título","Primero").put("Firma","Sí");
        Bitmap bitmap=Bitmap.createBitmap(8,10,Bitmap.Config.ARGB_8888);ByteArrayOutputStream image=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,image);bitmap.recycle();
        String ref=c.photos.store(image.toByteArray());a.getJSONArray("photos").put(ref);c.save(a);
        JSONObject b=Catalog.copy(a);b.put("id",UUID.randomUUID().toString());b.getJSONObject("fields").put("Título","Segundo");c.save(b);
        ByteArrayOutputStream output=new ByteArrayOutputStream();ArchiveBackup.write(c,output);byte[] archive=output.toByteArray();
        ArchiveBackup.Manifest manifest=ArchiveBackup.inspect(new ByteArrayInputStream(archive));
        assertEquals(1,manifest.refs.size());assertEquals(2,manifest.catalog.getJSONArray("items").length());
        // Exported CSV with images omitted remains readable and keeps custom metadata.
        StringWriter csv=new StringWriter();c.writeCsv(csv,false);
        JSONObject portable=Catalog.fromCsv(csv.toString());assertEquals(0,portable.getJSONArray("items").getJSONObject(0).getJSONArray("photos").length());
        c.delete(a.getString("id"));c.delete(b.getString("id"));c.cleanupPhotos();assertFalse(c.photos.exists(ref));
        ImportPlanner.Plan plan=ImportPlanner.build(manifest.catalog,c.list(),ImportPlanner.Mode.PRESERVE_COPIES);
        // A syntactically valid archive with corrupted image bytes must not import.
        ByteArrayOutputStream bad=new ByteArrayOutputStream();
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(archive));ZipOutputStream out=new ZipOutputStream(bad)){
            ZipEntry e;while((e=in.getNextEntry())!=null){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)o.write(buf,0,n);byte[] raw=o.toByteArray();if(e.getName().startsWith("photos/"))raw[raw.length-1]^=1;out.putNextEntry(new ZipEntry(e.getName()));out.write(raw);out.closeEntry();}
        }
        try{ArchiveBackup.restore(c,manifest,plan,new ByteArrayInputStream(bad.toByteArray()));fail("corrupt archive");}catch(IOException expected){}
        assertEquals(0,c.items().length());assertFalse(c.photos.exists(ref));
        ArchiveBackup.restore(c,manifest,plan,new ByteArrayInputStream(archive));
        assertEquals(2,c.items().length());assertArrayEquals(image.toByteArray(),c.photos.raw(ref));assertEquals("Sí",Catalog.field(c.list().get(0),"Firma"));
        ImportPlanner.Plan second=ImportPlanner.build(manifest.catalog,c.list(),ImportPlanner.Mode.PRESERVE_COPIES);
        assertEquals(2,second.skipped);assertEquals(0,second.added);c.close();
    }
}
