package dev.scanplan;

import android.graphics.Color;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import org.json.*;
import java.util.LinkedHashMap;

final class Board extends FrameLayout {
    final Main host;
    final boolean editable;
    final JSONObject saved;
    final LinkedHashMap<String,float[]> points = new LinkedHashMap<>();
    Board(Main host, JSONObject outfit, boolean editable) {
        super(host);
        this.host = host;
        this.editable = editable;
        saved = outfit == null ? null : outfit.optJSONObject("layout");
        setBackgroundColor(Color.WHITE);
        setElevation(host.dp(2));
    }
    void addItem(JSONObject item) {
        String id = item.optString("id");
        int index = points.size();
        JSONObject old = saved == null ? null : saved.optJSONObject(id);
        float[] pos = old == null ? new float[]{(index%3)/2f, ((index/3)%3)/2f} :
            new float[]{(float)old.optDouble("x",0),(float)old.optDouble("y",0)};
        points.put(id,pos);
        ImageView image = new ImageView(host);
        image.setTag(id);
        image.setContentDescription(item.optString("name"));
        addView(image,new LayoutParams(host.dp(112),host.dp(140)));
        host.loadPicture(image,item);
        if(editable) image.setOnTouchListener(new OnTouchListener(){
            float dx,dy;
            public boolean onTouch(android.view.View v, MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                    getParent().requestDisallowInterceptTouchEvent(true);
                    dx=e.getRawX()-image.getX(); dy=e.getRawY()-image.getY();
                } else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
                    pos[0]=clamp((e.getRawX()-dx)/Math.max(1,getWidth()-image.getWidth()));
                    pos[1]=clamp((e.getRawY()-dy)/Math.max(1,getHeight()-image.getHeight()));
                    place(image,pos);
                } else getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
        });
    }
    float clamp(float v){return Math.max(0,Math.min(1,v));}
    void place(android.view.View v,float[] p){
        v.setX(p[0]*Math.max(0,getWidth()-v.getWidth()));
        v.setY(p[1]*Math.max(0,getHeight()-v.getHeight()));
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);
        int height=Math.round(width*380f/350f);
        for(int i=0;i<getChildCount();i++){
            LayoutParams params=(LayoutParams)getChildAt(i).getLayoutParams();
            params.width=Math.round(width*112f/350f);
            params.height=Math.round(height*140f/380f);
        }
        super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
    }
    protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        for(int i=0;i<getChildCount();i++){android.view.View v=getChildAt(i);place(v,points.get(v.getTag()));}
    }
    void removeItem(String id){removeView(findViewWithTag(id));points.remove(id);}
    JSONObject snapshot() throws JSONException {
        JSONObject data=new JSONObject();
        for(String id:points.keySet()){float[] p=points.get(id);data.put(id,new JSONObject().put("x",p[0]).put("y",p[1]));}
        return data;
    }
}
