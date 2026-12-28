package com.vanlinux.katalog;

import org.json.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

final class CatalogAnalytics {
    static final class Amount {BigDecimal sum=BigDecimal.ZERO;int count;void add(BigDecimal n){sum=sum.add(n);count++;}}
    static final class Point {final YearMonth month;final BigDecimal sum;final int known;Point(YearMonth m,BigDecimal n,int k){month=m;sum=n;known=k;}}
    private static final class Event{final String id,currency;final LocalDate date;final BigDecimal amount;final int order;Event(String i,String c,LocalDate d,BigDecimal a,int o){id=i;currency=c;date=d;amount=a;order=o;}}
    final int total;int owned,wanted,loaned,missingCover,datedAcquisitions,undatedAcquisitions,invalidCopies;long copies;
    final Map<String,Integer> categories=new TreeMap<>(),states=new TreeMap<>(),reading=new LinkedHashMap<>();
    final SortedMap<YearMonth,Integer> acquisitions=new TreeMap<>();
    final SortedMap<String,Amount> costs=new TreeMap<>(),values=new TreeMap<>();
    final SortedMap<String,List<Point>> history=new TreeMap<>();
    final List<CollectorTools.Series> series;
    CatalogAnalytics(List<JSONObject> items){
        total=items.size();List<Event> events=new ArrayList<>();int order=0;
        for(JSONObject o:items){
            categories.merge(o.optString("category"),1,Integer::sum);String state=Catalog.field(o,"Estado");states.merge(state.isEmpty()?"Sin estado":state,1,Integer::sum);
            if(!CatalogFilter.cover(o))missingCover++;if(Arrays.asList("Deseado","Reservado").contains(state))wanted++;if(CollectorTools.borrowed(o))loaned++;
            if(!CollectorTools.owned(o))continue;
            owned++;
            String number=Catalog.field(o,"Ejemplares").trim();try{int n=number.isEmpty()?1:Integer.parseInt(number);if(n<=0)throw new NumberFormatException();copies+=n;}catch(Exception e){invalidCopies++;}
            if(CollectorTools.readable(o))reading.merge(CatalogFilter.reading(o),1,Integer::sum);
            LocalDate acquisition=CatalogFilter.date(Catalog.field(o,"Fecha de adquisición"));if(acquisition!=null){datedAcquisitions++;acquisitions.merge(YearMonth.from(acquisition),1,Integer::sum);}else undatedAcquisitions++;
            BigDecimal cost=CatalogFilter.money(Catalog.field(o,"Precio")),value=CatalogFilter.money(Catalog.field(o,"Valor estimado"));
            if(cost!=null)costs.computeIfAbsent(CatalogFilter.currency(Catalog.field(o,"Moneda")),k->new Amount()).add(cost);
            if(value!=null)values.computeIfAbsent(CatalogFilter.valueCurrency(o),k->new Amount()).add(value);
            try{JSONArray a=CollectorTools.history(o,CollectorTools.VALUES);for(int i=0;i<a.length();i++){JSONObject h=a.optJSONObject(i);if(h==null)continue;LocalDate d=CatalogFilter.date(h.optString("fecha"));BigDecimal v=CatalogFilter.money(h.optString("valor"));String c=CatalogFilter.currency(h.optString("moneda"));if(d!=null&&v!=null)events.add(new Event(o.optString("id"),c,d,v,order++));}}catch(Exception ignored){}
        }
        series=CollectorTools.series(items);buildHistory(events);
    }
    /** Month-end carry-forward only for dated values, by currency, current owned cohort.
     * Missing historical valuations are unknown, not zero; same-day last event wins. */
    private void buildHistory(List<Event> events){
        if(events.isEmpty())return;
        events.sort(Comparator.comparing((Event e)->e.date).thenComparingInt(e->e.order));YearMonth end=YearMonth.from(events.get(events.size()-1).date),start=YearMonth.from(events.get(0).date);
        YearMonth limit=end.minusMonths(23);if(start.isBefore(limit))start=limit;
        Map<String,Event> latest=new HashMap<>();int idx=0;
        for(YearMonth month=start;!month.isAfter(end);month=month.plusMonths(1)){
            while(idx<events.size()&&!events.get(idx).date.isAfter(month.atEndOfMonth())){Event e=events.get(idx++);latest.put(e.id,e);}
            Map<String,Amount> sums=new TreeMap<>();for(Event e:latest.values())sums.computeIfAbsent(e.currency,k->new Amount()).add(e.amount);
            Set<String> currencies=new TreeSet<>(history.keySet());currencies.addAll(sums.keySet());
            for(String currency:currencies){Amount a=sums.get(currency);history.computeIfAbsent(currency,k->new ArrayList<>()).add(new Point(month,a==null?null:a.sum,a==null?0:a.count));}
        }
    }
    static String amount(BigDecimal n){return n==null?"":n.stripTrailingZeros().toPlainString();}
}
