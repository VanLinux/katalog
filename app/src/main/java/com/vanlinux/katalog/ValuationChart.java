package com.vanlinux.katalog;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;
import java.math.BigDecimal;

/** Small, responsive native chart; the full exact values are supplied in an adjacent text view/dialog. */
final class ValuationChart extends View {
    private final List<CatalogAnalytics.Point> points;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int ink,grid,accent;private final float dp;
    ValuationChart(Context context,List<CatalogAnalytics.Point> points,int ink,int grid,int accent){
        super(context);this.points=points;this.ink=ink;this.grid=grid;this.accent=accent;dp=getResources().getDisplayMetrics().density;
        StringBuilder desc=new StringBuilder("Valoraciones por mes. ");for(CatalogAnalytics.Point p:points)desc.append(p.month).append(": ").append(p.sum==null?"sin dato":CatalogAnalytics.amount(p.sum)).append(", ").append(p.known).append(" fichas; ");
        setContentDescription(desc.toString());setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private String compact(double x){if(x>=1e12)return String.format(Locale.ROOT,"%.1e",x);if(x>=1e6)return String.format(Locale.ROOT,"%.1f M",x/1e6);if(x>=1e3)return String.format(Locale.ROOT,"%.1f k",x/1e3);return String.format(Locale.ROOT,"%.0f",x);}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(points.isEmpty())return;
        float left=58*dp,right=getWidth()-14*dp,top=20*dp,bottom=getHeight()-35*dp;if(right<=left||bottom<=top)return;
        double max=0;for(CatalogAnalytics.Point p:points)if(p.sum!=null)max=Math.max(max,p.sum.doubleValue());if(max<=0)max=1;
        paint.setTextSize(11*dp);paint.setStrokeWidth(dp);paint.setTextAlign(Paint.Align.RIGHT);
        for(int i=0;i<=3;i++){float y=bottom-(bottom-top)*i/3;paint.setColor(grid);canvas.drawLine(left,y,right,y,paint);paint.setColor(ink);canvas.drawText(compact(max*i/3),left-4*dp,y+3*dp,paint);}
        float priorX=0,priorY=0;boolean prior=false;paint.setColor(accent);paint.setStrokeWidth(2.5f*dp);
        for(int i=0;i<points.size();i++){CatalogAnalytics.Point p=points.get(i);if(p.sum==null){prior=false;continue;}float x=points.size()==1?(left+right)/2:left+(right-left)*i/(points.size()-1),y=(float)(bottom-(bottom-top)*p.sum.doubleValue()/max);if(prior)canvas.drawLine(priorX,priorY,x,y,paint);canvas.drawCircle(x,y,3.5f*dp,paint);prior=true;priorX=x;priorY=y;}
        paint.setStrokeWidth(dp);paint.setColor(ink);paint.setTextAlign(Paint.Align.LEFT);canvas.drawText(points.get(0).month.toString(),left,bottom+19*dp,paint);
        if(points.size()>1){paint.setTextAlign(Paint.Align.RIGHT);canvas.drawText(points.get(points.size()-1).month.toString(),right,bottom+19*dp,paint);}
    }
}
