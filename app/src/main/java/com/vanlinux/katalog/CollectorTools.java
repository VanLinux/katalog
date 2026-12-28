package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

final class CollectorTools {
    static final String LOANS="Historial de préstamos", VALUES="Historial de valor", PROGRESS="Progreso de lectura (%)", PRIORITY="Prioridad de deseo";
    static boolean hidden(String k){return LOANS.equals(k)||VALUES.equals(k);}
    static JSONArray history(JSONObject item,String key)throws JSONException{
        String raw=Catalog.field(item,key);return raw.isEmpty()?new JSONArray():new JSONArray(raw);
    }
    static boolean borrowed(JSONObject o){return "Prestado".equals(Catalog.field(o,"Estado"));}
    static boolean owned(JSONObject o){return Arrays.asList("En colección","Prestado").contains(Catalog.field(o,"Estado"));}
    static void loan(JSONObject item,String person,String due)throws Exception{
        if(!owned(item)||borrowed(item))throw new IOException("Solo se puede prestar una pieza disponible");
        if(person.trim().isEmpty())throw new IOException("Indica a quién se presta");
        if(!due.isEmpty()&&LocalDate.parse(due).isBefore(LocalDate.now()))throw new IOException("La devolución prevista no puede estar en el pasado");
        JSONArray a=history(item,LOANS);a.put(new JSONObject().put("persona",person.trim()).put("inicio",LocalDate.now().toString()).put("prevista",due));
        item.getJSONObject("fields").put(LOANS,a.toString()).put("Estado","Prestado").put("Prestado a",person.trim()).put("Fecha de préstamo",LocalDate.now().toString());
    }
    static void returned(JSONObject item)throws Exception{
        if(!borrowed(item))throw new IOException("No hay préstamo activo");
        JSONArray a=history(item,LOANS);JSONObject last=a.optJSONObject(a.length()-1);
        if(last==null||last.has("devolución")){last=new JSONObject().put("persona",Catalog.field(item,"Prestado a")).put("inicio",Catalog.field(item,"Fecha de préstamo"));a.put(last);}
        last.put("devolución",LocalDate.now().toString());
        item.getJSONObject("fields").put(LOANS,a.toString()).put("Estado","En colección").put("Prestado a","").put("Fecha de préstamo","");
    }
    static void valuation(JSONObject item,String value,String currency)throws Exception{
        BigDecimal amount=new BigDecimal(value);if(amount.signum()<0||amount.precision()>24)throw new IOException("Valor no válido");
        if(!currency.matches("[A-Z]{3}"))throw new IOException("Moneda de tres letras, por ejemplo MXN");
        JSONArray a=history(item,VALUES);a.put(new JSONObject().put("fecha",LocalDate.now().toString()).put("valor",amount.toPlainString()).put("moneda",currency));
        item.getJSONObject("fields").put(VALUES,a.toString()).put("Valor estimado",amount.toPlainString()).put("Moneda de valoración",currency);
    }
    static void reading(JSONObject item,String value)throws Exception{
        int p=Integer.parseInt(value);if(p<0||p>100)throw new IOException("El progreso debe estar entre 0 y 100");
        item.getJSONObject("fields").put(PROGRESS,String.valueOf(p)).put("Estado de lectura",p==0?"Pendiente":p==100?"Terminado":"En progreso");
    }
    static boolean readable(JSONObject o){return Arrays.asList("Libros","Cómics","Mangas","Revistas").contains(o.optString("category"));}
    static int positive(String s){try{int n=Integer.parseInt(s.trim());return n>0&&n<=10000?n:0;}catch(Exception e){return 0;}}
    static final class Series{
        final String name, category, edition;final List<JSONObject> items=new ArrayList<>();final SortedSet<Integer> owned=new TreeSet<>();int total;
        Series(JSONObject o){name=Catalog.field(o,"Serie");category=o.optString("category");edition=Catalog.field(o,"Edición");}
        String summary(){if(total==0)return owned.size()+" tomos distintos · total desconocido";List<String> missing=new ArrayList<>();int count=0;for(int n=1;n<=total;n++)if(!owned.contains(n)){count++;if(missing.size()<30)missing.add(String.valueOf(n));}return (total-count)+"/"+total+" · "+(count==0?"Completa":"Faltan "+count+": "+String.join(", ",missing)+(count>30?"…":""));}
    }
    static List<Series> series(List<JSONObject> items){
        Map<String,Series> groups=new TreeMap<>();
        for(JSONObject o:items){String name=Catalog.field(o,"Serie").trim();if(name.isEmpty())continue;String key=o.optString("category")+"\u001f"+name.toLowerCase(Locale.ROOT)+"\u001f"+Catalog.field(o,"Edición").trim().toLowerCase(Locale.ROOT);Series a=groups.computeIfAbsent(key,k->new Series(o));a.items.add(o);a.total=Math.max(a.total,positive(Catalog.field(o,"Total de tomos")));int n=positive(Catalog.field(o,"Número / tomo"));if(n>0&&owned(o))a.owned.add(n);}
        return new ArrayList<>(groups.values());
    }
}
