package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/** Portable reports, separate from backups. No images, borrower names or notes are exported. */
final class CatalogReport {
    static final String[] INVENTORY={"Título","Autor / artista","Editorial / sello","Edición","Año","Identificador (ISBN / ISSN / EAN / UPC)","Serie","Número / tomo","Estado","Ejemplares","Conservación","Ubicación","Fecha de adquisición","Precio","Moneda","Valor estimado","Moneda de valoración","Género","Etiquetas","Estado de lectura"};
    // Protect spreadsheet applications from evaluating imported titles/fields as formulas.
    static String safeCell(String s){String t=s.trim();return (!t.isEmpty()&&"=+-@".indexOf(t.charAt(0))>=0||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))?"'"+s:s;}
    private static void row(Writer w,List<String> fields)throws IOException{List<String> clean=new ArrayList<>();for(String f:fields)clean.add(safeCell(f));w.write(Csv.write(Collections.singletonList(clean)));}
    static void inventory(List<JSONObject> items,Writer out)throws IOException{
        List<String> headers=new ArrayList<>();headers.add("Categoría");headers.addAll(Arrays.asList(INVENTORY));headers.add("Carátula");row(out,headers);
        for(JSONObject o:items){List<String> vals=new ArrayList<>();vals.add(o.optString("category"));for(String field:INVENTORY)vals.add(Catalog.field(o,field));vals.add(CatalogFilter.cover(o)?"Sí":"No");row(out,vals);}out.flush();
    }
    static void metrics(CatalogAnalytics a,String scope,Writer out)throws IOException{
        row(out,Arrays.asList("Indicador","Grupo","Periodo","Moneda","Valor","Fichas con dato","Alcance"));
        metric(out,"Registros","","","",String.valueOf(a.total),"",scope);
        metric(out,"Fichas propias","","","",String.valueOf(a.owned),"",scope);
        metric(out,"Ejemplares propios con cantidad válida","","","",String.valueOf(a.copies),String.valueOf(a.owned-a.invalidCopies),scope);
        metric(out,"Deseados o reservados","","","",String.valueOf(a.wanted),"",scope);
        metric(out,"Préstamos activos","","","",String.valueOf(a.loaned),"",scope);
        metric(out,"Sin carátula","","","",String.valueOf(a.missingCover),"",scope);
        metric(out,"Sin fecha válida de adquisición","","","",String.valueOf(a.undatedAcquisitions),"",scope);
        for(Map.Entry<String,Integer> e:a.categories.entrySet())metric(out,"Categoría",e.getKey(),"","",String.valueOf(e.getValue()),"",scope);
        for(Map.Entry<String,Integer> e:a.states.entrySet())metric(out,"Estado",e.getKey(),"","",String.valueOf(e.getValue()),"",scope);
        for(Map.Entry<String,Integer> e:a.reading.entrySet())metric(out,"Lectura (fichas propias)",e.getKey(),"","",String.valueOf(e.getValue()),"",scope);
        for(Map.Entry<YearMonth,Integer> e:a.acquisitions.entrySet())metric(out,"Adquisiciones de fichas propias","",e.getKey().toString(),"",String.valueOf(e.getValue()),"",scope);
        for(Map.Entry<String,CatalogAnalytics.Amount> e:a.costs.entrySet())metric(out,"Costo declarado","","",e.getKey(),CatalogAnalytics.amount(e.getValue().sum),String.valueOf(e.getValue().count),scope);
        for(Map.Entry<String,CatalogAnalytics.Amount> e:a.values.entrySet())metric(out,"Valor estimado actual","","",e.getKey(),CatalogAnalytics.amount(e.getValue().sum),String.valueOf(e.getValue().count),scope);
        for(Map.Entry<String,List<CatalogAnalytics.Point>> e:a.history.entrySet())for(CatalogAnalytics.Point p:e.getValue())metric(out,"Última valoración conocida al cierre del mes","",p.month.toString(),e.getKey(),CatalogAnalytics.amount(p.sum),String.valueOf(p.known),scope);
        for(CollectorTools.Series s:a.series)metric(out,"Serie",s.category+" · "+s.name+" · "+s.edition,"","",s.summary(),"",scope);
        out.flush();
    }
    private static void metric(Writer w,String indicator,String group,String period,String currency,String val,String count,String scope)throws IOException{row(w,Arrays.asList(indicator,group,period,currency,val,count,scope));}
    static String esc(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    private static void h(Writer w,String title)throws IOException{w.write("<h2>"+esc(title)+"</h2>");}
    private static void p(Writer w,String v)throws IOException{w.write("<p>"+esc(v)+"</p>");}
    private static void startTable(Writer w,String... headers)throws IOException{w.write("<table><thead><tr>");for(String s:headers)w.write("<th>"+esc(s)+"</th>");w.write("</tr></thead><tbody>");}
    private static void tr(Writer w,String... values)throws IOException{w.write("<tr>");for(String s:values)w.write("<td>"+esc(s)+"</td>");w.write("</tr>");}
    private static void endTable(Writer w)throws IOException{w.write("</tbody></table>");}
    private static void counts(Writer w,String title,Map<String,Integer> data)throws IOException{h(w,title);startTable(w,"Grupo","Fichas");for(Map.Entry<String,Integer> e:data.entrySet())tr(w,e.getKey(),String.valueOf(e.getValue()));endTable(w);}
    static void html(List<JSONObject> items,CatalogAnalytics a,String scope,Writer out)throws IOException{
        out.write("<!doctype html><html lang=\"es\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>Katalog · Reporte</title><style>body{max-width:1200px;margin:24px auto;padding:0 16px;color:#3c3836;background:#fbf1c7;font:15px system-ui,sans-serif}h1{font-size:36px;color:#79740e}h2{border-bottom:1px solid #bdae93;padding-bottom:7px;margin-top:28px}table{border-collapse:collapse;width:100%;margin:10px 0}th,td{border:1px solid #d5c4a1;padding:8px;text-align:left;overflow-wrap:anywhere}th{background:#ebdbb2}thead{display:table-header-group}.scroll{overflow-x:auto}@media print{body{background:white;color:black;margin:0;padding:0;font-size:10pt}h2{break-after:avoid}tr{break-inside:avoid}.scroll{overflow:visible}table{font-size:9pt}}</style></head><body>");
        out.write("<h1>katalog · Reporte de colección</h1>");p(out,"Fecha: "+LocalDate.now()+" · "+scope);
        h(out,"Resumen");startTable(out,"Indicador","Cantidad");tr(out,"Registros",String.valueOf(a.total));tr(out,"Fichas propias",String.valueOf(a.owned));tr(out,"Ejemplares propios con cantidad válida",String.valueOf(a.copies));tr(out,"Deseados y reservados",String.valueOf(a.wanted));tr(out,"Préstamos activos",String.valueOf(a.loaned));tr(out,"Sin carátula",String.valueOf(a.missingCover));tr(out,"Sin fecha válida de adquisición (propias)",String.valueOf(a.undatedAcquisitions));if(a.invalidCopies>0)tr(out,"Cantidades inválidas (excluidas de ejemplares)",String.valueOf(a.invalidCopies));endTable(out);
        counts(out,"Categorías",a.categories);counts(out,"Estados",a.states);counts(out,"Lectura de fichas propias",a.reading);
        h(out,"Importes declarados por moneda");p(out,"Importes totales por ficha propia, sin conversiones ni multiplicación por ejemplares. Los importes ausentes o inválidos no se cuentan.");
        startTable(out,"Tipo","Moneda","Importe","Fichas con dato");for(Map.Entry<String,CatalogAnalytics.Amount> e:a.costs.entrySet())tr(out,"Costo de adquisición",e.getKey(),CatalogAnalytics.amount(e.getValue().sum),String.valueOf(e.getValue().count));for(Map.Entry<String,CatalogAnalytics.Amount> e:a.values.entrySet())tr(out,"Valor estimado actual",e.getKey(),CatalogAnalytics.amount(e.getValue().sum),String.valueOf(e.getValue().count));endTable(out);
        h(out,"Adquisiciones por mes");startTable(out,"Mes","Fichas propias");for(Map.Entry<YearMonth,Integer> e:a.acquisitions.entrySet())tr(out,e.getKey().toString(),String.valueOf(e.getValue()));endTable(out);
        h(out,"Evolución de valoraciones");p(out,"Último valor conocido por ficha propia al cierre de cada mes (hasta 24 meses, terminando en el último registro histórico). No representa el total real de la colección en esa fecha; una ficha sin historial queda fuera. No se suman monedas distintas.");
        startTable(out,"Mes","Moneda","Suma conocida","Fichas con dato");for(Map.Entry<String,List<CatalogAnalytics.Point>> e:a.history.entrySet())for(CatalogAnalytics.Point point:e.getValue())tr(out,point.month.toString(),e.getKey(),point.sum==null?"Sin dato":CatalogAnalytics.amount(point.sum),point.known+" / "+a.owned);endTable(out);
        h(out,"Series");startTable(out,"Categoría","Serie","Edición","Progreso");for(CollectorTools.Series s:a.series)tr(out,s.category,s.name,s.edition,s.summary());endTable(out);
        h(out,"Inventario");out.write("<div class=\"scroll\">");startTable(out,"Categoría","Título","Autor / artista","Edición","Año","Estado","Ejemplares","Ubicación","Precio","Valor estimado");
        for(JSONObject o:items)tr(out,o.optString("category"),Catalog.title(o),Catalog.field(o,"Autor / artista"),Catalog.field(o,"Edición"),Catalog.field(o,"Año"),Catalog.field(o,"Estado"),Catalog.field(o,"Ejemplares"),Catalog.field(o,"Ubicación"),Catalog.field(o,"Precio")+" "+Catalog.field(o,"Moneda"),Catalog.field(o,"Valor estimado")+" "+CatalogFilter.valueCurrency(o));
        endTable(out);out.write("</div>");p(out,"Este reporte no es un respaldo: no incluye imágenes, historiales personales ni todos los campos de una ficha.");out.write("</body></html>");out.flush();
    }
}
