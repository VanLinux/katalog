package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.net.URI;
import java.util.*;

final class FieldRules {
    static final String[] TYPES={"Texto","Número","Fecha ISO","Sí / No","Lista","URL","Archivo local","Calificación"};
    static JSONObject rule(JSONObject data,String cat,String field){
        JSONObject all=data.optJSONObject("categoryRules"), c=all==null?null:all.optJSONObject(cat), r=c==null?null:c.optJSONObject(field);
        return r==null?new JSONObject():r;
    }
    static void validateRule(JSONObject r)throws JSONException{
        if(!Arrays.asList(TYPES).contains(r.optString("type")))throw new JSONException("Tipo de campo inválido");
        if("Lista".equals(r.optString("type"))){JSONArray opts=r.getJSONArray("options");if(opts.length()==0)throw new JSONException("Lista sin opciones");for(int i=0;i<opts.length();i++)if(!(opts.get(i) instanceof String)||opts.getString(i).trim().isEmpty())throw new JSONException("Opción inválida");}
        String def=r.optString("default");if(!def.isEmpty())try{validate(r,"Valor predeterminado",def);}catch(IOException e){throw new JSONException(e.getMessage());}
    }
    static void validate(JSONObject r,String key,String value)throws IOException{
        if(value.trim().isEmpty()){if(r.optBoolean("required"))throw new IOException("Campo obligatorio: "+key);return;}
        try{switch(r.optString("type")){
            case "Número": new BigDecimal(value);break;
            case "Calificación": int stars=Integer.parseInt(value);if(stars<1||stars>5)throw new Exception();break;
            case "Fecha ISO": LocalDate.parse(value);break;
            case "Sí / No": if(!Arrays.asList("Sí","No").contains(value))throw new Exception();break;
            case "Lista": JSONArray a=r.getJSONArray("options");boolean found=false;for(int i=0;i<a.length();i++)if(value.equals(a.getString(i)))found=true;if(!found)throw new Exception();break;
            case "URL": URI u=new URI(value);if(!Arrays.asList("https","http").contains(u.getScheme())||u.getHost()==null)throw new Exception();break;
        }}catch(Exception e){throw new IOException("Formato no válido en "+key+" ("+r.optString("type")+")");}
    }
    static String defaultValue(JSONObject data,String cat,String key){return rule(data,cat,key).optString("default","");}
    static void check(JSONObject data)throws JSONException{
        if(!data.has("categoryRules"))return;JSONObject rules=data.getJSONObject("categoryRules");Iterator<String> cs=rules.keys();
        while(cs.hasNext()){JSONObject fields=rules.getJSONObject(cs.next());Iterator<String> fs=fields.keys();while(fs.hasNext())validateRule(fields.getJSONObject(fs.next()));}
    }
    static JSONObject rules(JSONObject data)throws JSONException{return data.has("categoryRules")?new JSONObject(data.getJSONObject("categoryRules").toString()):new JSONObject();}
}
