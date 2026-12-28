package com.vanlinux.katalog;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.RuntimeEnvironment;
import java.util.*;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class CollectorToolsTest {
    private JSONObject book(String title,String number,String state)throws Exception{
        JSONObject o=Catalog.item("Libros");o.getJSONObject("fields").put("Título",title).put("Serie","Serie A").put("Número / tomo",number).put("Total de tomos","3").put("Estado",state);return o;
    }
    @Test public void seriesCountsDistinctOwnedVolumes()throws Exception{
        CollectorTools.Series s=CollectorTools.series(Arrays.asList(book("A","1","En colección"),book("Otra edición","1","En colección"),book("B","2","Prestado"),book("C","3","Deseado"))).get(0);
        assertEquals(2,s.owned.size());assertTrue(s.summary().contains("Faltan 1: 3"));
    }
    @Test public void loanValueAndReadingHistories()throws Exception{
        JSONObject o=book("A","1","En colección");CollectorTools.loan(o,"Ana","");assertTrue(CollectorTools.borrowed(o));CollectorTools.returned(o);assertFalse(CollectorTools.borrowed(o));assertTrue(CollectorTools.history(o,CollectorTools.LOANS).getJSONObject(0).has("devolución"));
        CollectorTools.valuation(o,"250.50","MXN");CollectorTools.valuation(o,"300","MXN");assertEquals(2,CollectorTools.history(o,CollectorTools.VALUES).length());CollectorTools.reading(o,"100");assertEquals("Terminado",Catalog.field(o,"Estado de lectura"));
        try{CollectorTools.reading(o,"101");fail();}catch(IOException expected){}
    }
    @Test public void rulesAndOrderPersistAndRoundTrip()throws Exception{
        Catalog c=new Catalog(RuntimeEnvironment.getApplication());try{
            c.configure("Libros","Páginas",new JSONObject().put("type","Número").put("required",true));c.reorder("Libros",2,-1);
            JSONObject b=book("A","1","En colección");try{c.save(b);fail();}catch(IOException expected){}
            b.getJSONObject("fields").put("Páginas","120");c.save(b);
            StringWriter csv=new StringWriter();c.writeCsv(csv,false);JSONObject restored=Catalog.fromCsv(csv.toString());
            assertEquals("Número",FieldRules.rule(restored,"Libros","Páginas").getString("type"));
            assertEquals("Páginas",restored.getJSONObject("categories").getJSONArray("Libros").getString(1));
            StringWriter json=new StringWriter();c.writeJson(json);assertTrue(new JSONObject(json.toString()).has("categoryRules"));
        }finally{c.close();}
    }
}
