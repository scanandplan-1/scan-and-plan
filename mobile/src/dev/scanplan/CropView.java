package dev.scanplan;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class CropView extends View {
    final Bitmap bitmap;
    final RectF image = new RectF(), selection = new RectF();
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    float startX, startY;

    CropView(Context context, Bitmap bitmap) {
        super(context);
        this.bitmap = bitmap;
        setContentDescription("Протяните рамку вокруг вещи");
    }
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), resolveSize((int)(320 * getResources().getDisplayMetrics().density), height));
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        float scale = Math.min((float)w/bitmap.getWidth(), (float)h/bitmap.getHeight());
        float dx = (w-scale*bitmap.getWidth())/2, dy = (h-scale*bitmap.getHeight())/2;
        image.set(dx,dy,w-dx,h-dy);
        selection.set(image);
    }
    protected void onDraw(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        canvas.drawBitmap(bitmap,null,image,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xff00aaff);
        paint.setStrokeWidth(4);
        canvas.drawRect(selection,paint);
    }
    public boolean onTouchEvent(MotionEvent event) {
        float x=Math.max(image.left,Math.min(image.right,event.getX()));
        float y=Math.max(image.top,Math.min(image.bottom,event.getY()));
        if(event.getAction()==MotionEvent.ACTION_DOWN){ startX=x; startY=y; }
        selection.set(Math.min(startX,x),Math.min(startY,y),Math.max(startX,x),Math.max(startY,y));
        if(event.getAction()==MotionEvent.ACTION_UP && (selection.width()<4 || selection.height()<4))selection.set(image);
        invalidate();
        return true;
    }
    Bitmap result() {
        float sx=bitmap.getWidth()/image.width(), sy=bitmap.getHeight()/image.height();
        int left=Math.min(bitmap.getWidth()-1,(int)((selection.left-image.left)*sx));
        int top=Math.min(bitmap.getHeight()-1,(int)((selection.top-image.top)*sy));
        int right=Math.min(bitmap.getWidth(),Math.round((selection.right-image.left)*sx));
        int bottom=Math.min(bitmap.getHeight(),Math.round((selection.bottom-image.top)*sy));
        return Bitmap.createBitmap(bitmap,left,top,Math.max(1,right-left),Math.max(1,bottom-top));
    }
}
