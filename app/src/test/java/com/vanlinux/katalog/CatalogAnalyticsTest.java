package com.vanlinux.katalog;

import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.*;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class CatalogAnalyticsTest {
    private JSONObject item(String cat,String title,String state)throws Exception{
        JSONObject o=Catalog.item(cat);o.getJSONObject("fields").put("Título",title).put("Estado",state);return o;
    }
    private JSONObject fields(JSONObject o)throws Exception{return o.getJSONObject("fields");}
    private JSONObject event(String date,String amount,String currency)throws Exception{return new JSONObject().put("fecha",date).put("valor",amount).put("moneda",currency);}
    @Test public void combinesFiltersAccentInsensitiveAndIsbn()throws Exception{
        JSONObject book=item("Libros","Crónica del tránsito","En colección");
        fields(book).put("Autor / artista","Álvaro García").put("Etiquetas","Movilidad, investigación").put("Año","2021").put("Fecha de adquisición","2026-01-05").put("Precio","200.50").put("ISBN-10","0306406152");
        CatalogFilter f=new CatalogFilter();f.categories.add("Libros");f.categories.add("Mangas");f.states.add("En colección");f.author="alvaro";f.tag="investigacion";f.yearFrom="2020";f.yearTo="2022";f.dateFrom="2026-01-01";f.dateTo="2026-02-01";f.priceFrom="200";f.priceTo="201";f.currency="MXN";f.photo=CatalogFilter.WITHOUT;f.validate();
        assertTrue(f.matches(book,"transito garcia"));assertTrue(f.matches(book,"978-0-306-40615-7"));assertFalse(f.matches(book,"otro"));
        f=CatalogFilter.fromJson(f.toJson());assertTrue(f.matches(book,"cronica"));f.states.clear();f.states.add("Deseado");assertFalse(f.matches(book,""));
        f.dateFrom="2026-02-29";try{f.validate();fail("Invalid date accepted");}catch(IOException expected){}
    }
    @Test public void rejectsIncomparablePriceFilter()throws Exception{
        CatalogFilter f=new CatalogFilter();f.priceFrom="100";try{f.validate();fail();}catch(IOException expected){}
        f.currency="MXN";f.priceTo="10";try{f.validate();fail();}catch(IOException expected){}
        f.priceTo="10e999999";try{f.validate();fail();}catch(IOException expected){}
    }
    @Test public void inventoryMetricsKeepCurrenciesAndOwnedSeparate()throws Exception{
        JSONObject a=item("Libros","Uno","En colección"),b=item("CD","Dos","Prestado"),c=item("Mangas","Deseado","Deseado");
        fields(a).put("Precio","100.25").put("Valor estimado","125.50").put("Ejemplares","2").put("Fecha de adquisición","2025-01-05");
        fields(b).put("Precio","10").put("Moneda","USD").put("Valor estimado","150").put("Moneda de valoración","MXN").put("Ejemplares","xyz");
        fields(c).put("Precio","999").put("Valor estimado","999");
        CatalogAnalytics math=new CatalogAnalytics(Arrays.asList(a,b,c));
        assertEquals(3,math.total);assertEquals(2,math.owned);assertEquals(2,math.copies);assertEquals(1,math.invalidCopies);assertEquals(1,math.wanted);assertEquals(1,math.loaned);
        assertEquals("100.25",CatalogAnalytics.amount(math.costs.get("MXN").sum));assertEquals("10",CatalogAnalytics.amount(math.costs.get("USD").sum));assertEquals("275.5",CatalogAnalytics.amount(math.values.get("MXN").sum));assertEquals(2,math.values.get("MXN").count);
        assertEquals(Integer.valueOf(1),math.acquisitions.get(YearMonth.of(2025,1)));assertEquals(1,math.undatedAcquisitions);
    }
    @Test public void historyCarriesLatestValueExcludesMissingAndHandlesCurrencyChange()throws Exception{
        JSONObject a=item("Libros","A","En colección"),b=item("Libros","B","En colección"),c=item("Libros","C","En colección"),d=item("Libros","D","Vendido");
        fields(a).put(CollectorTools.VALUES,new JSONArray().put(event("2025-03-10","150","MXN")).put(event("2025-01-05","100","MXN")).put(event("2025-03-10","160","MXN")).put(event("2025-04-02","12","USD")).toString());
        fields(b).put(CollectorTools.VALUES,new JSONArray().put(event("2025-02-15","30","MXN")).toString());
        fields(c).put("Valor estimado","9999");fields(d).put(CollectorTools.VALUES,new JSONArray().put(event("2025-04-01","1000","MXN")).toString());
        CatalogAnalytics result=new CatalogAnalytics(Arrays.asList(a,b,c,d));List<CatalogAnalytics.Point> mxn=result.history.get("MXN");
        assertEquals(4,mxn.size());assertEquals("100",CatalogAnalytics.amount(mxn.get(0).sum));assertEquals("130",CatalogAnalytics.amount(mxn.get(1).sum));assertEquals("190",CatalogAnalytics.amount(mxn.get(2).sum));assertEquals("30",CatalogAnalytics.amount(mxn.get(3).sum));assertEquals(1,mxn.get(3).known);
        assertEquals("12",CatalogAnalytics.amount(result.history.get("USD").get(0).sum));assertEquals(3,result.owned);
    }
    @Test public void reportsAreEscapedAndCountsAgree()throws Exception{
        JSONObject a=item("Libros","=HYPERLINK(\"x\") <script>&","En colección");
        fields(a).put("Notas","PRIVATE NOTE").put("Prestado a","PRIVATE NAME").put("Precio","15.50");
        List<JSONObject> records=Collections.singletonList(a);CatalogAnalytics analytics=new CatalogAnalytics(records);
        StringWriter html=new StringWriter();CatalogReport.html(records,analytics,"Filtro <especial>",html);
        assertTrue(html.toString().contains("&lt;script&gt;&amp;"));assertFalse(html.toString().contains("<script>"));assertFalse(html.toString().contains("PRIVATE"));
        StringWriter csv=new StringWriter();CatalogReport.inventory(records,csv);List<List<String>> parsed=Csv.parse(csv.toString());assertEquals(2,parsed.size());assertTrue(parsed.get(1).get(1).startsWith("'="));assertFalse(csv.toString().contains("PRIVATE"));
        StringWriter metrics=new StringWriter();CatalogReport.metrics(analytics,"Catálogo completo",metrics);List<List<String>> rows=Csv.parse(metrics.toString());assertTrue(rows.stream().anyMatch(r->r.get(0).equals("Costo declarado")&&r.get(3).equals("MXN")&&r.get(4).equals("15.5")));
    }
}
