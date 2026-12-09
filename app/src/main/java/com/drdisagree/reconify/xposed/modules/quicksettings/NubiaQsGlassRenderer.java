package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Draws a lightweight glass surface inside the native tile shape; no background capture. */
public final class NubiaQsGlassRenderer {
    private NubiaQsGlassRenderer() {}
    public static boolean draw(Canvas canvas, GradientDrawable tile, float density,
            int opacity, int tint, int highlight, int reflection, int depth,
            BooleanSupplier allowed) {
        return draw(canvas,tile,density,opacity,tint,highlight,reflection,depth,allowed,false);
    }

    /** Notification cards use a clearer rim, without changing tile or slider styling. */
    public static boolean drawNotification(Canvas canvas, GradientDrawable card, float density,
            int opacity, int tint, int highlight, int reflection, int depth,
            BooleanSupplier allowed) {
        return draw(canvas,card,density,opacity,tint,highlight,reflection,depth,allowed,true);
    }

    private static boolean draw(Canvas canvas, GradientDrawable tile, float density,
            int opacity, int tint, int highlight, int reflection, int depth,
            BooleanSupplier allowed, boolean notification) {
        if (!allowed.getAsBoolean() || !Float.isFinite(density) || density <= 0
                || tile.getBounds().isEmpty() || (tile.getShape() != GradientDrawable.RECTANGLE
                && tile.getShape() != GradientDrawable.OVAL)) return false;
        RectF b = new RectF(tile.getBounds());
        Path shape = shape(tile,b,0);
        float unit = Math.min(density, Math.min(b.width(),b.height()) / 20f);
        int checkpoint = canvas.saveLayer(b,null);
        boolean complete = false;
        try {
            if (!allowed.getAsBoolean()) return false;
            canvas.clipPath(shape);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            ColorStateList color = tile.getColor();
            int nativeColor = color == null ? Color.WHITE : color.getColorForState(tile.getState(), color.getDefaultColor());
            float mix = clamp(tint) / 100f;
            int r = Math.round(255 + (Color.red(nativeColor)-255)*mix);
            int g = Math.round(255 + (Color.green(nativeColor)-255)*mix);
            int bl = Math.round(255 + (Color.blue(nativeColor)-255)*mix);
            p.setColor(Color.argb(Math.round(255*clamp(opacity)/100f),r,g,bl));
            canvas.drawPath(shape,p);
            int reflectionAlpha = Math.round(105*clamp(reflection)/100f);
            // The notification glass controls are independent: a clear fill must not
            // also fade the reflection and depth shaders through Paint's alpha.
            if(notification)p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(b.left,b.top,b.left,b.bottom,
                    new int[]{Color.argb(reflectionAlpha,255,255,255),0x00ffffff,0x00ffffff},
                    new float[]{0f,0.42f,1f},Shader.TileMode.CLAMP));
            canvas.drawPath(shape,p);p.setShader(null);
            int depthAlpha = Math.round(80*clamp(depth)/100f);
            if(notification)p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(b.left,b.top,b.left,b.bottom,0x00000000,
                    Color.argb(depthAlpha,0,0,0),Shader.TileMode.CLAMP));
            canvas.drawPath(shape,p);p.setShader(null);
            if(notification){
                // One delicate light-catching contour, following the native card shape.
                // Keeping it to one stroke avoids a separate dark outline around clear glass.
                float strength=clamp(highlight)/100f;
                float lightStroke=Math.max(0.5f,1f*unit);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(lightStroke);
                p.setColor(Color.WHITE);
                p.setShader(new LinearGradient(b.left,b.top,b.left,b.bottom,
                        new int[]{Color.argb(Math.round(160*strength),255,255,255),
                                Color.argb(Math.round(85*strength),255,255,255),
                                Color.argb(Math.round(135*strength),255,255,255)},
                        new float[]{0f,0.5f,1f},Shader.TileMode.CLAMP));
                canvas.drawPath(shape(tile,b,lightStroke/2f),p);
            }else{
                float stroke = Math.max(0.5f, 1.2f*unit);
                Path inset = shape(tile,b,stroke/2f);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);
                p.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,
                        Color.argb(Math.round(210*clamp(highlight)/100f),255,255,255),
                        Color.argb(Math.round(60*clamp(highlight)/100f),255,255,255),Shader.TileMode.CLAMP));
                canvas.drawPath(inset,p);
            }
            complete = allowed.getAsBoolean();
            return complete;
        } finally {
            try { if (!complete) canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR); }
            finally { canvas.restoreToCount(checkpoint); }
        }
    }
    private static int clamp(int value) { return Math.max(0,Math.min(100,value)); }
    private static Path shape(GradientDrawable tile,RectF source,float inset) {
        RectF b=new RectF(source);b.inset(inset,inset);Path path=new Path();
        if(b.isEmpty())return path;
        if(tile.getShape()==GradientDrawable.OVAL) path.addOval(b,Path.Direction.CW);
        else {
            float[] radii=tile.getCornerRadii();
            if(radii==null){radii=new float[8];Arrays.fill(radii,tile.getCornerRadius());}
            else radii=radii.clone();
            for(int i=0;i<radii.length;i++)radii[i]=Math.max(0,radii[i]-inset);
            path.addRoundRect(b,radii,Path.Direction.CW);
        }
        return path;
    }
}
